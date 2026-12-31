package hu.csalad.messenger.ui

import hu.csalad.messenger.data.Options
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import hu.csalad.messenger.data.Images
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.chunkCount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** A fájlküldés az apphoz tartozik, így a csevegésből kilépve is befejeződik. */
object Uploads {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private class Upload(val name: String, val percent: Int)

    private val running = mutableStateMapOf<String, Upload>()

    fun send(context: Context, chatId: String, uri: Uri, asName: String? = null) {
        val app = context.applicationContext
        fun toast(text: String) = Toast.makeText(app, text, Toast.LENGTH_LONG).show()
        if (chatId in running) {
            toast("Várd meg, amíg az előző fájl felmegy.")
            return
        }
        running[chatId] = Upload(asName ?: "fájl", 0)
        scope.launch {
            try {
                val (name, bytes) = readFile(app, uri, asName)
                if (chunkCount(bytes.size) == 0) {
                    Repo.sendMedia(app, chatId, Kind.FILE, bytes, 0, ::toast, name)
                } else {
                    running[chatId] = Upload(name, 0)
                    Repo.sendLargeFile(app, chatId, name, bytes, { running[chatId] = Upload(name, it) }, ::toast)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(Repo.describe(e))
            } finally {
                running.remove(chatId)
            }
        }
    }

    /** A kiválasztott képek, videók és fájlok egymás után mennek fel, utánuk a szöveg. */
    fun sendAll(context: Context, chatId: String, uris: List<Uri>, note: String = "") {
        val app = context.applicationContext
        fun toast(text: String) = Toast.makeText(app, text, Toast.LENGTH_LONG).show()
        if (chatId in running) {
            toast("Várd meg, amíg az előző felmegy.")
            return
        }
        running[chatId] = Upload("küldés előkészítése", 0)
        scope.launch {
            try {
                uris.forEachIndexed { index, uri ->
                    val count = if (uris.size > 1) " (${index + 1}/${uris.size})" else ""
                    try {
                        val type = app.contentResolver.getType(uri).orEmpty()
                        if (type.startsWith("video/")) {
                            running[chatId] = Upload("videó tömörítése$count", 0)
                            val (name, bytes) = prepareVideo(app, uri)
                            if (chunkCount(bytes.size) == 0) {
                                Repo.sendMedia(app, chatId, Kind.FILE, bytes, 0, ::toast, name)
                            } else {
                                running[chatId] = Upload("videó$count", 0)
                                Repo.sendLargeFile(
                                    app, chatId, name, bytes,
                                    { running[chatId] = Upload("videó$count", it) }, ::toast
                                )
                            }
                        } else if (!type.startsWith("image/")) {
                            running[chatId] = Upload("fájl$count", 0)
                            val (name, bytes) = readFile(app, uri, null)
                            if (chunkCount(bytes.size) == 0) {
                                Repo.sendMedia(app, chatId, Kind.FILE, bytes, 0, ::toast, name)
                            } else {
                                Repo.sendLargeFile(
                                    app, chatId, name, bytes,
                                    { running[chatId] = Upload(name, it) }, ::toast
                                )
                            }
                        } else {
                            running[chatId] = Upload("kép$count", index * 100 / uris.size)
                            val bytes = Images.compress(app, uri, Options.hdImages)
                            Repo.sendMedia(app, chatId, Kind.IMAGE, bytes, 0, ::toast)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        toast(Repo.describe(e))
                    }
                }
                if (note.isNotBlank()) Repo.sendText(chatId, note.trim(), null, ::toast)
            } finally {
                running.remove(chatId)
            }
        }
    }

    @Composable
    fun Progress(chatId: String) {
        val upload = running[chatId] ?: return
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
            Text(
                "⬆ ${upload.name}… ${upload.percent}%",
                style = MaterialTheme.typography.labelMedium
            )
            LinearProgressIndicator(
                progress = { upload.percent / 100f },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
