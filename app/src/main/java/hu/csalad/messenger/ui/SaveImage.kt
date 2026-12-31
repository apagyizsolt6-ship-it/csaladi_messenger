package hu.csalad.messenger.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Look
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.isVideoName
import hu.csalad.messenger.data.safeFileName
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val saving = MainScope()

private fun toast(context: Context, text: String) =
    Toast.makeText(context, text, Toast.LENGTH_LONG).show()

/** Van-e a telefonra menthető tartalma. */
val Message.isSavable: Boolean
    get() = kind == Kind.IMAGE || kind == Kind.AUDIO || kind == Kind.FILE

/** Egy kép mentése a telefon képei közé. */
fun saveImage(context: Context, chatId: String, messageId: String) =
    saveToPhone(
        context, chatId,
        listOf(Message(messageId, "", Kind.IMAGE, "", null, null, 0, 0, emptyMap(), false))
    )

/** Képek a Galériába, videók a Filmek közé, minden más a Letöltésekbe; a menü bezárása után is végigfut. */
fun saveToPhone(context: Context, chatId: String, items: List<Message>) {
    val app = context.applicationContext
    if (Build.VERSION.SDK_INT < 29) {
        toast(app, "A mentéshez Android 10 vagy újabb telefon kell.")
        return
    }
    val wanted = items.filter { it.isSavable }
    if (wanted.isEmpty()) {
        toast(app, "Ebben nincs menthető kép vagy fájl.")
        return
    }
    saving.launch {
        var saved = 0
        var last = ""
        var error: Exception? = null
        for (item in wanted) {
            try {
                val file = Repo.loadMedia(app, chatId, item.id, item.parts)
                last = withContext(Dispatchers.IO) { store(app, file, item) }
                saved++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e
            }
        }
        val failure = error
        toast(
            app,
            when {
                failure != null -> "Elmentve: $saved / ${wanted.size}. " + Repo.describe(failure)
                saved == 1 -> "Elmentve: $last"
                else -> "$saved elem elmentve"
            }
        )
    }
}

/** A telefon közös mappájába teszi; a hely nevét adja vissza. */
fun store(context: Context, file: File, item: Message): String {
    if (Build.VERSION.SDK_INT < 29) throw IOException("Android 10 vagy újabb kell.")
    val time = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
    val name: String
    val type: String
    if (item.kind == Kind.IMAGE) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        type = bounds.outMimeType ?: "image/jpeg"
        name = "kep_${time}_${item.id.take(4)}." + type.substringAfter('/').replace("jpeg", "jpg")
    } else {
        name = if (item.kind == Kind.AUDIO) "hang_$time.m4a" else safeFileName(item.text)
        type = if (item.kind == Kind.AUDIO) "audio/mp4" else MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"
    }
    val isVideo = item.kind == Kind.FILE && isVideoName(name)
    val (collection, folder, label) = when {
        item.kind == Kind.IMAGE -> Triple(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_PICTURES,
            "Galéria → CsaladiMessenger"
        )
        isVideo -> Triple(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_MOVIES,
            "Galéria → CsaladiMessenger"
        )
        else -> Triple(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_DOWNLOADS,
            "Letöltések → CsaladiMessenger"
        )
    }
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, type)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/CsaladiMessenger/")
    }
    val uri = resolver.insert(collection, values) ?: throw IOException("A telefonra nem lehet menteni.")
    try {
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
            ?: throw IOException("A telefonra nem lehet menteni.")
    } catch (e: Exception) {
        // Félbemaradt, üres fájl ne maradjon a telefonon
        resolver.delete(uri, null, null)
        throw e
    }
    return label
}

/** A kép a vágólapra kerül, más appba beilleszthető. */
fun copyImage(context: Context, chatId: String, messageId: String) {
    val app = context.applicationContext
    saving.launch {
        try {
            val source = Repo.loadMedia(app, chatId, messageId)
            val copy = withContext(Dispatchers.IO) {
                val folder = File(app.cacheDir, "files/$messageId").apply { mkdirs() }
                source.copyTo(File(folder, "kep.jpg"), overwrite = true)
            }
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", copy)
            app.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newUri(app.contentResolver, "Kép", uri))
            toast(app, "Kép a vágólapon")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast(app, Repo.describe(e))
        }
    }
}

/** A kapott kép legyen a csevegések háttere. */
fun useAsWallpaper(context: Context, chatId: String, messageId: String) {
    val app = context.applicationContext
    saving.launch {
        try {
            Look.setPhoto(app, Uri.fromFile(Repo.loadMedia(app, chatId, messageId)))
            toast(app, "Beállítva háttérképnek. A Beállításokban bármikor visszaállíthatod.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast(app, Repo.describe(e))
        }
    }
}
