package hu.csalad.messenger.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import hu.csalad.messenger.data.Repo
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

/** Egy kép mentése a telefon képei közé; a menü bezárása után is végigfut. */
fun saveImage(context: Context, chatId: String, messageId: String) {
    val app = context.applicationContext
    fun toast(text: String) = Toast.makeText(app, text, Toast.LENGTH_LONG).show()
    if (Build.VERSION.SDK_INT < 29) {
        toast("A mentéshez Android 10 vagy újabb telefon kell.")
        return
    }
    saving.launch {
        try {
            val file = Repo.loadMedia(app, chatId, messageId)
            withContext(Dispatchers.IO) { addToPictures(app, file) }
            toast("Elmentve: Galéria → CsaladiMessenger")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast("A mentés nem sikerült. " + Repo.describe(e))
        }
    }
}

private fun addToPictures(context: Context, file: File) {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val type = bounds.outMimeType ?: "image/jpeg"
    val ending = type.substringAfter('/').replace("jpeg", "jpg")
    val time = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "kep_$time.$ending")
        put(MediaStore.MediaColumns.MIME_TYPE, type)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/CsaladiMessenger/")
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: throw IOException("A telefonra nem lehet menteni.")
    try {
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
            ?: throw IOException("A telefonra nem lehet menteni.")
    } catch (e: Exception) {
        // Félbemaradt, üres kép ne maradjon a galériában
        resolver.delete(uri, null, null)
        throw e
    }
}
