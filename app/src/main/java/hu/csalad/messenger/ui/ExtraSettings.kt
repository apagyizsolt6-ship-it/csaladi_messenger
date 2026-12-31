package hu.csalad.messenger.ui

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import hu.csalad.messenger.data.AppFont
import hu.csalad.messenger.data.BubbleShape
import hu.csalad.messenger.data.Look
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Options
import hu.csalad.messenger.data.Vibe

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FontAndBubblePicker() {
    val context = LocalContext.current
    Text("Betűtípus", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppFont.entries.forEach { font ->
            FilterChip(
                selected = Look.font == font,
                onClick = { Look.choose(context, font) },
                // Minden gomb a saját betűtípusával mutatja magát
                label = { Text(font.label, fontFamily = fontFamily(font)) }
            )
        }
    }
    Text(
        "Egyes telefonokon néhány betűtípus egyforma lehet.",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text("Buborék formája", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BubbleShape.entries.forEach { shape ->
            FilterChip(
                selected = Look.bubble == shape,
                onClick = { Look.choose(context, shape) },
                label = { Text(shape.label) }
            )
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun TypingSettings() {
    val context = LocalContext.current
    Toggle("Enter küldi az üzenetet", Options.enterSends) { Options.setEnterSends(context, it) }
    Toggle("A magában álló emoji nagy", Options.bigEmoji) { Options.setBigEmoji(context, it) }
    Toggle("HD képküldés (szebb, de több helyet foglal)", Options.hdImages) { Options.setHdImages(context, it) }
    Toggle("Kapott képek automatikus mentése", Options.autoSave) { Options.setAutoSave(context, it) }
    Toggle("Mondat eleje nagybetűvel", Options.capitalize) { Options.setCapitalize(context, it) }
    Toggle("„Éppen ír” jelzés küldése", Options.sendTyping) { Options.setSendTyping(context, it) }

    Text(
        "Formázás: *félkövér*, _dőlt_, ~áthúzott~. Időzítéshez tartsd nyomva a Küldés gombot.",
        style = MaterialTheme.typography.labelMedium
    )
    Text("Saját gyorsválaszok (+ menü)", style = MaterialTheme.typography.titleMedium)
    val replies = Options.quickReplies
    replies.forEachIndexed { index, reply ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(reply, Modifier.weight(1f))
            TextButton(
                enabled = index > 0,
                onClick = {
                    val moved = replies.toMutableList()
                    moved.add(index - 1, moved.removeAt(index))
                    Options.setQuickReplies(context, moved)
                }
            ) { Text("↑") }
            TextButton(onClick = {
                Options.setQuickReplies(context, replies.filterIndexed { i, _ -> i != index })
            }) { Text("Törlés") }
        }
    }
    var added by rememberSaveable { mutableStateOf("") }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = added,
            onValueChange = { added = it.take(60) },
            placeholder = { Text("Új mondat") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        TextButton(
            enabled = added.isNotBlank() && replies.size < 20,
            onClick = {
                Options.setQuickReplies(context, replies + added)
                added = ""
            }
        ) { Text("Hozzáad") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VibrationSettings(others: List<Member>) {
    val context = LocalContext.current
    Text("Rezgés személyenként", style = MaterialTheme.typography.titleMedium)
    Text(
        "Rezgésről felismered, ki írt. Koppintásra ki is próbálhatod.",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    others.forEach { member ->
        Text(member.name)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Vibe.entries.forEach { vibe ->
                FilterChip(
                    selected = Options.vibe(member.uid) == vibe,
                    onClick = {
                        Options.setVibe(context, member.uid, vibe)
                        tryVibe(context, vibe)
                    },
                    label = { Text(vibe.label) }
                )
            }
        }
    }
}

private fun tryVibe(context: Context, vibe: Vibe) {
    if (vibe == Vibe.NONE) return
    @Suppress("DEPRECATION")
    val vibrator = context.getSystemService(Vibrator::class.java) ?: return
    val pattern = vibe.pattern ?: longArrayOf(0, 250, 200, 250)
    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
}
