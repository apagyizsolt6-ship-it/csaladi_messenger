package hu.csalad.messenger.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.safeFileName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Amit egy másik appból a Családi Messengerrel osztottak meg. */
data class SharedContent(val uris: List<Uri>, val text: String)

/** Null, ha a kérés nem megosztás, vagy nincs benne semmi küldhető. */
fun sharedContent(context: Context, intent: Intent): SharedContent? {
    if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_SEND_MULTIPLE) return null
    if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    @Suppress("DEPRECATION")
    val found: List<Uri> = if (intent.action == Intent.ACTION_SEND) {
        listOfNotNull(
            if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else intent.getParcelableExtra(Intent.EXTRA_STREAM)
        )
    } else {
        intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
    }
    // Csak más app által átadott tartalom: a saját, belső fájljainkat nem küldjük el kérésre
    val uris = found.filter {
        it.scheme == "content" && it.authority?.startsWith(context.packageName) != true
    }.take(10)
    val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().take(4000)
    return if (uris.isEmpty() && text.isBlank()) null else SharedContent(uris, text)
}

/** Kinek menjen; a szöveg küldés előtt átírható. */
@Composable
fun ShareDialog(
    content: SharedContent,
    targets: List<Pair<String, String>>,
    onSend: (chatId: String, text: String) -> Unit,
    onDismiss: () -> Unit
) {
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var text by rememberSaveable { mutableStateOf(content.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (content.uris.isEmpty()) "Szöveg küldése" else "${content.uris.size} elem küldése")
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(4000) },
                    placeholder = { Text("Írj hozzá (nem kötelező)") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                targets.forEach { (id, name) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { chosen = id }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = chosen == id, onClick = { chosen = id })
                        Text(name)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = chosen != null && (content.uris.isNotEmpty() || text.isNotBlank()),
                onClick = { chosen?.let { onSend(it, text) } }
            ) { Text("Küldés") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Mégse") } }
    )
}

/** Kép, hang vagy fájl továbbadása egy másik appnak (pl. e-mail). */
suspend fun shareOut(context: Context, chatId: String, message: Message) {
    val source = Repo.loadMedia(context, chatId, message.id, message.parts)
    val (name, type) = when (message.kind) {
        Kind.IMAGE -> (if (message.isSticker) "matrica.png" else "kep.jpg") to "image/*"
        Kind.AUDIO -> "hang.m4a" to "audio/*"
        else -> safeFileName(message.text) to "*/*"
    }
    val copy = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "files/${message.id}").apply { mkdirs() }
        source.copyTo(File(folder, name), overwrite = true)
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", copy)
    val send = Intent(Intent.ACTION_SEND)
        .setType(context.contentResolver.getType(uri) ?: type)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Megosztás"))
}
