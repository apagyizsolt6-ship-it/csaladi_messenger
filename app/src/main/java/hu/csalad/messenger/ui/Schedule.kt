package hu.csalad.messenger.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import hu.csalad.messenger.data.Scheduled
import hu.csalad.messenger.data.listTimeLabel
import hu.csalad.messenger.data.timeLabel
import hu.csalad.messenger.service.ScheduledSend
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

private fun pickTime(context: Context, onPicked: (Long) -> Unit) {
    val now = LocalDateTime.now()
    DatePickerDialog(context, { _, year, month, day ->
        TimePickerDialog(context, { _, hour, minute ->
            val at = LocalDateTime.of(year, month + 1, day, hour, minute)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            onPicked(at)
        }, now.hour, now.minute, true).show()
    }, now.year, now.monthValue - 1, now.dayOfMonth).apply {
        datePicker.minDate = System.currentTimeMillis() - 1000
    }.show()
}

/** A következő ilyen óra: ma, vagy ha már elmúlt, holnap. */
private fun next(hour: Int): Long {
    val now = ZonedDateTime.now()
    val today = now.with(LocalTime.of(hour, 0))
    return (if (today.isAfter(now)) today else today.plusDays(1)).toInstant().toEpochMilli()
}

@Composable
fun ScheduleDialog(onDismiss: () -> Unit, onPicked: (Long) -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mikor menjen el?") },
        text = {
            Column {
                TextButton(onClick = { onPicked(System.currentTimeMillis() + 3_600_000) }) {
                    Text("1 óra múlva")
                }
                TextButton(onClick = { onPicked(next(20)) }) { Text("Este 8-kor") }
                TextButton(onClick = { onPicked(next(7)) }) { Text("Reggel 7-kor") }
                TextButton(onClick = { pickTime(context, onPicked) }) { Text("Saját időpont…") }
                Text(
                    "A telefonod küldi el, ezért legyen bekapcsolva és neten. Pár percet csúszhat.",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Mégse") } }
    )
}

/** A csevegésben várakozó időzített üzenetek. */
@Composable
fun ScheduledBanner(chatId: String) {
    val context = LocalContext.current
    var isOpen by remember { mutableStateOf(false) }
    val waiting = Scheduled.items.filter { it.chatId == chatId }.sortedBy { it.at }
    if (waiting.isEmpty()) return
    Text(
        "⏰ ${waiting.size} időzített üzenet várakozik",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { isOpen = true }
            .padding(horizontal = 20.dp, vertical = 8.dp)
    )
    if (isOpen) {
        AlertDialog(
            onDismissRequest = { isOpen = false },
            title = { Text("Időzített üzenetek") },
            text = {
                Column {
                    waiting.forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${listTimeLabel(item.at)} ${timeLabel(item.at)}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Text(item.text, maxLines = 2)
                            }
                            TextButton(onClick = { ScheduledSend.cancel(context, item.id) }) {
                                Text("Törlés")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { isOpen = false }) { Text("Bezárás") } }
        )
    }
}
