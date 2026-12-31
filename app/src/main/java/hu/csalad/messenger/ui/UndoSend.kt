package hu.csalad.messenger.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Message
import kotlinx.coroutines.delay

private const val UNDO_MS = 5_000L

/** Küldés után öt másodpercig egy gombbal visszavonható, amit most küldtél. */
@Composable
fun UndoSend(chatId: String, me: String, messages: List<Message>, onUndo: (List<Message>) -> Unit) {
    var last by remember(chatId) { mutableStateOf<String?>(null) }
    var fresh by remember(chatId) { mutableStateOf<List<String>>(emptyList()) }
    var round by remember(chatId) { mutableStateOf(0) }
    val newest = messages.firstOrNull()?.id

    LaunchedEffect(newest) {
        val before = last
        last = newest ?: return@LaunchedEffect
        if (before == null || messages.none { it.id == before }) return@LaunchedEffect
        val added = messages.takeWhile { it.id != before }.filter {
            // A hívás bejegyzése nem vonható vissza
            it.sender == me && it.kind != Kind.DELETED && !it.text.startsWith("📞 ") &&
                !it.text.startsWith("📹 ")
        }
        if (added.isNotEmpty()) {
            fresh = fresh + added.map { it.id }
            round++
        }
    }
    LaunchedEffect(round) {
        if (round > 0) {
            delay(UNDO_MS)
            fresh = emptyList()
        }
    }

    val shown = messages.filter { it.id in fresh && it.kind != Kind.DELETED }
    if (shown.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Elküldve", color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = {
            fresh = emptyList()
            onUndo(shown)
        }) { Text("Visszavonás", fontWeight = FontWeight.Bold) }
    }
}
