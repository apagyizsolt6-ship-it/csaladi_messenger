package hu.csalad.messenger.ui

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.media.MediaMetadataRetriever
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.TUNES
import hu.csalad.messenger.data.TuneGroup
import hu.csalad.messenger.data.durationLabel
import hu.csalad.messenger.service.Ringer
import hu.csalad.messenger.service.Sounds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Családtagonként külön csengőhang és üzenethang. */
@Composable
fun RingtoneSettings(members: List<Member>, me: String) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<Pair<String, String>?>(null) }
    var fades by remember { mutableStateOf(Sounds.fades(context)) }
    var vibrates by remember { mutableStateOf(Sounds.vibrates(context)) }

    Text("Saját csengőhang", fontWeight = FontWeight.Bold)
    val people = members.filter { it.uid != me }.map { it.uid to it.name } +
        (Sounds.EVERYONE to "Mindenki más")
    people.forEach { (key, name) ->
        Row(
            Modifier.fillMaxWidth().clickable { editing = key to name }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.Bold)
                // Az `editing` olvasása miatt a bezárás után frissül
                if (editing == null) {
                    Text("🎵 " + Sounds.label(context, key, Sounds.chosen(context, key)), fontSize = 13.sp)
                }
            }
            Text("Csere ›", color = MaterialTheme.colorScheme.primary)
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Fokozatosan hangosodjon", Modifier.weight(1f))
        Switch(fades, { fades = it; Sounds.setFades(context, it) })
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Rezgés saját hangnál", Modifier.weight(1f))
        Switch(vibrates, { vibrates = it; Sounds.setVibrates(context, it) })
    }
    editing?.let { (key, name) -> RingtonePicker(key, name) { editing = null } }
}

@Composable
fun RingtonePicker(key: String, name: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var group by remember { mutableStateOf<TuneGroup?>(TuneGroup.RING) }
    var ring by remember { mutableStateOf(Sounds.chosen(context, key)) }
    var message by remember { mutableStateOf(Sounds.message(context, key)) }
    var ownName by remember { mutableStateOf(Sounds.ownName(context, key)) }
    DisposableEffect(Unit) { onDispose { Ringer.stop() } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val app = context.applicationContext
        val title = app.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
        } ?: "Saját zene"
        scope.launch {
            try {
                withContext(Dispatchers.IO) { Sounds.importOwn(app, key, uri, title) }
                ownName = title
                ring = Sounds.OWN
                Ringer.preview(app, Sounds.OWN, key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(app, e.message ?: "A zene nem olvasható.", Toast.LENGTH_LONG).show()
            }
        }
    }

    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(14.dp), Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$name hangja", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onDismiss) { Text("Kész") }
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TuneGroup.entries.forEach {
                        FilterChip(group == it, { group = it }, { Text(it.label) })
                    }
                    FilterChip(group == null, { group = null }, { Text("📁 Saját zene") })
                }
                val isMessage = group == TuneGroup.MESSAGE
                fun pick(id: String?) {
                    if (isMessage) {
                        message = id
                        Sounds.setMessage(context, key, id)
                    } else {
                        ring = id
                        Sounds.choose(context, key, id)
                    }
                    if (id == null) Ringer.stop() else Ringer.preview(context, id, key)
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (group == null) {
                        item {
                            OutlinedButton(
                                onClick = { picker.launch(arrayOf("audio/*")) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("+ Zene választása a telefonról") }
                        }
                        val title = ownName
                        if (title != null) {
                            item { TuneRow(title, "a saját fájlod", ring == Sounds.OWN) { pick(Sounds.OWN) } }
                            item { Segment(key) }
                        }
                    } else {
                        item {
                            TuneRow("A telefon alap hangja", "nincs külön hang", (if (isMessage) message else ring) == null) {
                                pick(null)
                            }
                        }
                        items(TUNES.filter { it.group == group }, key = { it.id }) { tune ->
                            TuneRow(tune.name, tune.sub, (if (isMessage) message else ring) == tune.id) {
                                pick(tune.id)
                            }
                        }
                    }
                }
                TextButton(onClick = { Ringer.stop() }) { Text("■ Lejátszás leállítása") }
            }
        }
    }
}

@Composable
private fun TuneRow(name: String, sub: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("▶", Modifier.padding(end = 14.dp))
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.Bold)
                Text(sub, fontSize = 12.sp)
            }
            if (selected) Text("✓", fontWeight = FontWeight.Bold)
        }
    }
}

/** A saját zene melyik része szóljon. */
@Composable
private fun Segment(key: String) {
    val context = LocalContext.current
    val length = remember(Sounds.ownName(context, key)) {
        runCatching {
            MediaMetadataRetriever().run {
                setDataSource(Sounds.ownFile(context, key).path)
                val value = extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toInt()
                release()
                value
            }
        }.getOrNull() ?: 0
    }
    if (length <= 0) return
    var range by remember(length) {
        val (from, to) = Sounds.segment(context, key)
        mutableStateOf(from.toFloat()..(if (to > 0) to else length).toFloat())
    }
    Column {
        Text("Honnan induljon? ${durationLabel(range.start.toLong())} – ${durationLabel(range.endInclusive.toLong())}")
        RangeSlider(
            value = range,
            onValueChange = { range = it },
            valueRange = 0f..length.toFloat(),
            onValueChangeFinished = {
                Sounds.setSegment(context, key, range.start.toInt(), range.endInclusive.toInt())
                Ringer.preview(context, Sounds.OWN, key)
            }
        )
    }
}
