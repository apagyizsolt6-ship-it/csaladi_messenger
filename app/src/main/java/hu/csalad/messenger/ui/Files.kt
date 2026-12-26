package hu.csalad.messenger.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.safeFileName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** Ennyi fér el biztosan egy ingyenes Firestore-dokumentumban. */
private const val MAX_FILE = 900 * 1024

/** A kiválasztott fájl neve és tartalma. */
suspend fun readFile(context: Context, uri: Uri): Pair<String, ByteArray> =
    withContext(Dispatchers.IO) {
        val name = context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        val safe = safeFileName(name ?: "fajl")
        if (safe.endsWith(".apk", ignoreCase = true)) {
            throw IOException("Telepítő fájlt biztonsági okból nem lehet küldeni.")
        }
        val result = ByteArrayOutputStream()
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                result.write(buffer, 0, count)
                if (result.size() > MAX_FILE) {
                    throw IOException("Túl nagy fájl: legfeljebb 900 KB küldhető.")
                }
            }
        } ?: throw IOException("A fájl nem olvasható.")
        safe to result.toByteArray()
    }

/** Letölti (ha még nincs meg), és megnyitja egy alkalmas appal. */
suspend fun openFile(context: Context, chatId: String, messageId: String, name: String) {
    val source = Repo.loadMedia(context, chatId, messageId)
    val safe = safeFileName(name)
    if (safe.endsWith(".apk", ignoreCase = true)) throw IOException("Telepítő fájlt nem nyitok meg.")
    val copy = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "files/$messageId").apply { mkdirs() }
        source.copyTo(File(folder, safe), overwrite = true)
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", copy)
    val type = MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(safe.substringAfterLast('.', "").lowercase()) ?: "*/*"
    val view = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, type)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(view)
    } catch (e: ActivityNotFoundException) {
        // Nincs hozzá megjelenítő: legalább továbbadható vagy elmenthető
        val share = Intent(Intent.ACTION_SEND)
            .setType(type)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(share, safe))
    }
}
