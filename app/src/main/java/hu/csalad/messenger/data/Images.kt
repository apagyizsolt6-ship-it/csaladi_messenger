package hu.csalad.messenger.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

object Images {
    private const val MAX_SIDE = 1600
    private const val MAX_BYTES = 400 * 1024

    // Az egy dokumentumba még beleférő legnagyobb méret
    private const val HD_SIDE = 2560
    private const val HD_BYTES = CHUNK_BYTES

    /** Kicsinyít és tömörít, hogy a kép beleférjen egy ingyenes Firestore-dokumentumba. */
    suspend fun compress(context: Context, uri: Uri, hd: Boolean = false): ByteArray = withContext(Dispatchers.IO) {
        val side = if (hd) HD_SIDE else MAX_SIDE
        val source = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("A kép nem olvasható.")
        val rotation = ExifInterface(source.inputStream()).rotationDegrees
        var bitmap = decode(source, side) ?: throw IOException("Ez a képformátum nem olvasható.")

        val scale = minOf(1f, side.toFloat() / max(bitmap.width, bitmap.height))
        if (scale < 1f || rotation != 0) {
            val matrix = Matrix().apply {
                postScale(scale, scale)
                postRotate(rotation.toFloat())
            }
            bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }

        fit(bitmap, hd)
    }

    /** Addig tömörít és kicsinyít, amíg belefér a megengedett méretbe. */
    fun fit(source: Bitmap, hd: Boolean = false): ByteArray {
        var bitmap = source
        var quality = if (hd) 92 else 82
        var result = jpeg(bitmap, quality)
        while (result.size > if (hd) HD_BYTES else MAX_BYTES) {
            if (quality > 50) {
                quality -= 10
            } else {
                bitmap = Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * 0.75f).roundToInt().coerceAtLeast(1),
                    (bitmap.height * 0.75f).roundToInt().coerceAtLeast(1),
                    true
                )
            }
            result = jpeg(bitmap, quality)
        }
        return result
    }

    /** Négyzetes, kicsi profilkép, hogy elférjen a tag adatai között. */
    suspend fun avatar(context: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val full = compress(context, uri)
        val bitmap = decode(full, 512) ?: throw IOException("A kép nem olvasható.")
        val side = minOf(bitmap.width, bitmap.height)
        val square = Bitmap.createBitmap(
            bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side
        )
        jpeg(Bitmap.createScaledBitmap(square, 256, 256, true), 80)
    }

    fun fromBytes(bytes: ByteArray): Bitmap? = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

    suspend fun load(file: File, maxSide: Int): Bitmap = withContext(Dispatchers.IO) {
        decode(file.readBytes(), maxSide) ?: throw IOException("Sérült kép.")
    }

    private fun decode(bytes: ByteArray, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun jpeg(bitmap: Bitmap, quality: Int): ByteArray =
        ByteArrayOutputStream().also {
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it)
        }.toByteArray()
}
