package hu.csalad.messenger.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import hu.csalad.messenger.data.Options
import java.time.LocalTime
import java.time.ZonedDateTime

/** A következő reggel 7 óra. */
private fun nextMorning(): Long {
    val now = ZonedDateTime.now()
    val today = now.with(LocalTime.of(7, 0))
    return (if (today.isAfter(now)) today else today.plusDays(1)).toInstant().toEpochMilli()
}

@Composable
fun MuteDialog(chatId: String, title: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    fun choose(until: Long?) {
        Options.setMute(context, chatId, until)
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$title némítása") },
        text = {
            Column {
                Text("Az üzenetek megjönnek, csak értesítés nem lesz róluk. A hívások szólnak.")
                TextButton(onClick = { choose(System.currentTimeMillis() + 3_600_000) }) {
                    Text("1 órára")
                }
                TextButton(onClick = { choose(nextMorning()) }) { Text("Reggel 7-ig") }
                TextButton(onClick = { choose(Long.MAX_VALUE) }) { Text("Amíg vissza nem kapcsolom") }
                if (Options.isMuted(chatId)) {
                    TextButton(onClick = { choose(null) }) { Text("Némítás feloldása") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Mégse") } }
    )
}
