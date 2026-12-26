package hu.csalad.messenger.ui

import hu.csalad.messenger.data.savedChatId
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hu.csalad.messenger.data.FAMILY_CHAT
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.Options
import hu.csalad.messenger.data.QUOTA_BYTES
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.directChatId
import hu.csalad.messenger.data.estimatedSize
import hu.csalad.messenger.data.sizeLabel
import kotlinx.coroutines.CancellationException

private const val OLD_MS = 30L * 24 * 60 * 60 * 1000

private class Stored(val chatId: String, val message: Message, val bytes: Long)

/** A családi és a saját kettes csevegéseim. */
fun myChats(me: String, members: List<Member>): List<String> =
    listOf(FAMILY_CHAT, savedChatId(me)) + members.filter { it.uid != me }.map { directChatId(me, it.uid) }

private suspend fun collect(context: Context, chats: List<String>): List<Stored> =
    chats.flatMap { chat ->
        Repo.mediaMessages(chat).map { message ->
            val bytes = message.size.takeIf { it > 0 }
                ?: Repo.cachedSize(context, message.id).takeIf { it > 0 }
                ?: estimatedSize(message.kind, message.durationMs)
            Stored(chat, message, bytes)
        }
    }

/** Törölni csak a saját küldésű fájlt lehet, ezt a Firebase-szabályok is így engedik. */
private fun oldOwnFiles(all: List<Stored>, me: String): List<Stored> {
    val limit = System.currentTimeMillis() - OLD_MS
    return all.filter {
        it.message.kind == Kind.FILE && it.message.sender == me &&
            !it.message.isPending && it.message.createdAt in 1 until limit
    }
}

private fun delete(context: Context, stored: Stored, onError: (String) -> Unit) =
    Repo.deleteMessage(context, stored.chatId, stored.message, isLast = false, onError = onError)

/** Ha be van kapcsolva, naponta egyszer törli a 30 napnál régebbi saját fájlokat. */
suspend fun autoClean(context: Context, me: String) {
    if (!Options.autoClean) return
    val prefs = context.getSharedPreferences("egyeb", Context.MODE_PRIVATE)
    val now = System.currentTimeMillis()
    if (now - prefs.getLong("cleanedAt", 0) < 24L * 60 * 60 * 1000) return
    try {
        val members = Repo.memberList()
        oldOwnFiles(collect(context, myChats(me, members)), me).forEach { delete(context, it) {} }
        prefs.edit().putLong("cleanedAt", now).apply()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Net nélkül majd legközelebb
    }
}

@Composable
fun StorageSettings(me: String, members: List<Member>) {
    val context = LocalContext.current
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    var version by remember { mutableIntStateOf(0) }
    var failure by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<List<Stored>?>(null) }
    val all by produceState<List<Stored>?>(null, version, members.size) {
        value = try {
            failure = null
            collect(context, myChats(me, members))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = Repo.describe(e)
            emptyList()
        }
    }
    val found = all
    if (found == null) {
        CircularProgressIndicator()
        return
    }
    failure?.let {
        Text(it, color = MaterialTheme.colorScheme.error)
        return
    }
    val total = found.sumOf { it.bytes }
    Text("${sizeLabel(total)} / 1 GiB (becsült)", style = MaterialTheme.typography.titleLarge)
    LinearProgressIndicator(
        progress = { (total.toFloat() / QUOTA_BYTES).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth()
    )
    if (total > QUOTA_BYTES * 8 / 10) {
        Text("Hamarosan megtelik a tárhely.", color = MaterialTheme.colorScheme.error)
    }
    listOf("📷 Képek" to Kind.IMAGE, "🎤 Hangüzenetek" to Kind.AUDIO, "📄 Fájlok" to Kind.FILE)
        .forEach { (label, kind) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label)
                Text(sizeLabel(found.filter { it.message.kind == kind }.sumOf { it.bytes }))
            }
        }
    Text(
        "A családi és a saját csevegéseid alapján számolva. A pontos érték a Firebase oldalán van.",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    val files = found.filter { it.message.kind == Kind.FILE }.sortedByDescending { it.bytes }.take(5)
    if (files.isNotEmpty()) {
        Text("Legnagyobb fájlok", style = MaterialTheme.typography.titleMedium)
        files.forEach { stored ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stored.message.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sizeLabel(stored.bytes), style = MaterialTheme.typography.labelMedium)
                }
                if (stored.message.sender == me) {
                    TextButton(onClick = { removing = listOf(stored) }) { Text("Törlés") }
                }
            }
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Régi fájljaim automatikus törlése", fontWeight = FontWeight.Bold)
            Text("30 nap után, mindenkinél.", style = MaterialTheme.typography.labelMedium)
        }
        Switch(checked = Options.autoClean, onCheckedChange = { Options.setAutoClean(context, it) })
    }
    val old = oldOwnFiles(found, me)
    Button(enabled = old.isNotEmpty(), onClick = { removing = old }) {
        Text(if (old.isEmpty()) "Nincs 30 napnál régebbi fájlod" else "Régi fájljaim törlése")
    }

    removing?.let { list ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Törlöd a fájlt mindenkinél?") },
            text = {
                Text(
                    "${list.size} fájl, ${sizeLabel(list.sumOf { it.bytes })}. " +
                        "Nem hozható vissza. A telefonra már elmentett példányok megmaradnak."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    list.forEach { delete(context, it, ::toast) }
                    version++
                }) { Text("Törlés") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Mégse") } }
        )
    }
}
