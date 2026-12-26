package hu.csalad.messenger.ui

import hu.csalad.messenger.data.savedChatId
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import hu.csalad.messenger.data.FAMILY_CHAT
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.dateOf
import hu.csalad.messenger.data.otherMember
import hu.csalad.messenger.data.previewText
import hu.csalad.messenger.data.safeFileName
import hu.csalad.messenger.data.timeLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

private enum class Period(val label: String) {
    MONTH("Utolsó 30 nap"), YEAR("Idei év"), ALL("Minden");

    fun since(): Long = when (this) {
        MONTH -> System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        YEAR -> LocalDate.now().withDayOfYear(1).atStartOfDay(ZoneId.systemDefault())
            .toInstant().toEpochMilli()
        ALL -> 0
    }
}

private enum class What { TEXT, IMAGES, FILES }

/** A mentés az apphoz tartozik, a Beállításokból kilépve is lefut. */
private object Backup {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    var status by mutableStateOf<String?>(null)
        private set
    var isRunning by mutableStateOf(false)
        private set

    @RequiresApi(29)
    fun start(context: Context, what: What, period: Period, me: String, members: List<Member>) {
        if (isRunning) return
        val app = context.applicationContext
        isRunning = true
        status = "Mentés folyamatban…"
        scope.launch {
            status = try {
                run(app, what, period.since(), me, members)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Nem sikerült: ${Repo.describe(e)}"
            }
            isRunning = false
            Toast.makeText(app, status, Toast.LENGTH_LONG).show()
        }
    }

    @RequiresApi(29)
    private suspend fun run(
        context: Context,
        what: What,
        since: Long,
        me: String,
        members: List<Member>
    ): String {
        val names = members.associate { it.uid to it.name }
        var count = 0
        for (chat in myChats(me, members)) {
            val messages = Repo.messagesSince(chat, since)
            if (messages.isEmpty()) continue
            val title = if (chat == FAMILY_CHAT) "Család"
            else if (chat == savedChatId(me)) "Mentett üzenetek"
            else names[otherMember(chat, me)] ?: "Csevegés"
            when (what) {
                What.TEXT -> {
                    val name = safeFileName("$title ${LocalDate.now()}.txt")
                    write(context, DOWNLOADS, name, "text/plain", transcript(messages, names))
                    count++
                }
                What.IMAGES -> messages.filter { it.kind == Kind.IMAGE }.forEach { message ->
                    val name = "kep_${dateOf(message.createdAt)}_${message.id}.jpg"
                    if (!exists(context, PICTURES, name)) {
                        val bytes = Repo.loadMedia(context, chat, message.id).readBytes()
                        write(context, PICTURES, name, "image/jpeg", bytes)
                        count++
                    }
                }
                What.FILES -> messages.filter { it.kind == Kind.FILE }.forEach { message ->
                    val name = safeFileName("${message.id.take(4)}_${message.text}")
                    if (!exists(context, DOWNLOADS, name)) {
                        val bytes = Repo.loadMedia(context, chat, message.id, message.parts).readBytes()
                        val type = MimeTypeMap.getSingleton()
                            .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
                            ?: "application/octet-stream"
                        write(context, DOWNLOADS, name, type, bytes)
                        count++
                    }
                }
            }
        }
        return when {
            count == 0 -> "Nem volt új mentenivaló."
            what == What.TEXT -> "$count beszélgetés a Letöltések/CsaladiMessenger mappában."
            what == What.IMAGES -> "$count kép a galériában (CsaladiMessenger)."
            else -> "$count fájl a Letöltések/CsaladiMessenger mappában."
        }
    }

    private fun transcript(messages: List<Message>, names: Map<String, String>): ByteArray =
        messages.joinToString("\n") { message ->
            val who = names[message.sender] ?: "Volt tag"
            "${dateOf(message.createdAt)} ${timeLabel(message.createdAt)}  $who: " +
                if (message.kind == Kind.TEXT) message.text
                else previewText(message.kind, message.text)
        }.toByteArray()

    private val DOWNLOADS = "${Environment.DIRECTORY_DOWNLOADS}/CsaladiMessenger/"
    private val PICTURES = "${Environment.DIRECTORY_PICTURES}/CsaladiMessenger/"

    @RequiresApi(29)
    private fun collection(folder: String): Uri =
        if (folder == PICTURES) MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Downloads.EXTERNAL_CONTENT_URI

    @RequiresApi(29)
    private suspend fun exists(context: Context, folder: String, name: String): Boolean =
        withContext(Dispatchers.IO) {
            context.contentResolver.query(
                collection(folder),
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?",
                arrayOf(name, folder),
                null
            )?.use { it.count > 0 } ?: false
        }

    @RequiresApi(29)
    private suspend fun write(
        context: Context,
        folder: String,
        name: String,
        type: String,
        bytes: ByteArray
    ) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, type)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
        }
        val uri = context.contentResolver.insert(collection(folder), values)
            ?: throw IOException("A telefonra nem lehet menteni.")
        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            ?: throw IOException("A telefonra nem lehet menteni.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupSettings(me: String, members: List<Member>) {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT < 29) {
        Text("A mentéshez Android 10 vagy újabb telefon kell.")
        return
    }
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    Text("Mettől?", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Period.entries.forEach {
            FilterChip(selected = period == it, onClick = { period = it }, label = { Text(it.label) })
        }
    }
    listOf(
        "Beszélgetések mentése szövegként" to What.TEXT,
        "Képek mentése a galériába" to What.IMAGES,
        "Fájlok mentése a Letöltésekbe" to What.FILES
    ).forEach { (label, what) ->
        Button(
            enabled = !Backup.isRunning,
            onClick = { Backup.start(context, what, period, me, members) }
        ) { Text(label) }
    }
    Backup.status?.let { Text(it) }
}
