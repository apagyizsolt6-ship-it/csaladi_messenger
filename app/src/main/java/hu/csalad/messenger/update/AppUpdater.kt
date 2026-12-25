package hu.csalad.messenger.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import hu.csalad.messenger.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A GitHub-kiadásokból frissít. A repónak nyilvánosnak kell lennie. */
class AppUpdater(private val context: Context) {

    suspend fun fetchLatest(): UpdateInfo = withContext(Dispatchers.IO) {
        val connection = open("$RELEASES_URL/latest/download/update.txt")
        try {
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            UpdateInfo.parse(text) ?: throw IOException("Hibás a frissítés leírója.")
        } finally {
            connection.disconnect()
        }
    }

    /** Letölti és ellenőrzi az APK-t; a korábban már letöltött, ép fájlt újra felhasználja. */
    suspend fun download(info: UpdateInfo, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(directory, "csaladi-messenger-${info.versionName}.apk")
            if (target.exists() && sha256(target) == info.sha256) return@withContext target

            directory.listFiles()?.forEach { it.delete() }
            val connection = open("$RELEASES_URL/download/v${info.versionName}/csaladi-messenger.apk")
            try {
                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = 0L
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloaded += count
                            if (total > 0) onProgress(downloaded.toFloat() / total)
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }

            if (sha256(target) != info.sha256) {
                target.delete()
                throw IOException("A letöltött fájl sérült, próbáld újra.")
            }
            target
        }

    /**
     * Megnyitja a rendszer telepítőjét, vagy ha még nincs engedély, az engedélyező
     * beállítást. Igaz, ha a telepítő nyílt meg.
     */
    fun install(apk: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
        return true
    }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.useCaches = false
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            throw IOException(
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    "Nem található kiadott verzió."
                } else {
                    "A GitHub hibát jelzett ($code)."
                }
            )
        }
        return connection
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        // A CI írja be, melyik repóból készült az app
        const val RELEASES_URL = "https://github.com/${BuildConfig.GITHUB_REPO}/releases"
    }
}
