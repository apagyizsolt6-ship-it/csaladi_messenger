package hu.csalad.messenger.ui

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
                    Repo.sendMedia(app, chatId, hu.csalad.messenger.data.Kind.FILE, bytes, 0, ::toast, name)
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

    @Composable
    fun Progress(chatId: String) {
        val upload = running[chatId] ?: return
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
            Text(
                "📄 ${upload.name} küldése… ${upload.percent}%",
                style = MaterialTheme.typography.labelMedium
            )
            LinearProgressIndicator(
                progress = { upload.percent / 100f },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
