package hu.csalad.messenger.ui

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import hu.csalad.messenger.data.MAX_FILE_BYTES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val MAX_SECONDS = 150
private const val SMALL_BYTES = 4 * 1024 * 1024
private const val TARGET_BITS = 9L * 1024 * 1024 * 8

/** Ennél a videó a küldési korlát alá tömörítve, a neve és a tartalma. */
suspend fun prepareVideo(context: Context, uri: Uri): Pair<String, ByteArray> {
    val name = "video_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date()) + ".mp4"
    val (size, seconds) = withContext(Dispatchers.IO) {
        val size = context.contentResolver
            .query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { if (it.moveToFirst()) it.getLong(0) else null } ?: Long.MAX_VALUE
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val millis = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            size to (millis / 1000).toInt().coerceAtLeast(1)
        } finally {
            retriever.release()
        }
    }
    // A kicsi MP4 mehet, ahogy van
    if (size <= SMALL_BYTES && context.contentResolver.getType(uri) == "video/mp4") {
        return name to readFile(context, uri, name).second
    }
    if (seconds > MAX_SECONDS) throw IOException("Túl hosszú videó: legfeljebb 2 és fél perces mehet.")
    val output = File(context.cacheDir, "tomoritett.mp4")
    output.delete()
    try {
        val bitrate = (TARGET_BITS / seconds - 140_000).coerceIn(300_000L, 1_800_000L).toInt()
        compress(context, uri, output, bitrate)
        return withContext(Dispatchers.IO) {
            if (output.length() > MAX_FILE_BYTES) {
                throw IOException("A videó tömörítve is túl nagy, küldj rövidebbet.")
            }
            name to output.readBytes()
        }
    } finally {
        output.delete()
    }
}

/** A Transformer csak a fő szálról indítható. */
private suspend fun compress(context: Context, uri: Uri, output: File, bitrate: Int) =
    withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { waiting ->
            val encoders = DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder().setBitrate(bitrate).build()
                )
                .build()
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoders)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        waiting.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        waiting.resumeWithException(
                            IOException("Ezt a videót nem sikerült tömöríteni.", exportException)
                        )
                    }
                })
                .build()
            val item = EditedMediaItem.Builder(MediaItem.fromUri(uri))
                .setEffects(Effects(emptyList(), listOf(Presentation.createForHeight(480))))
                .build()
            waiting.invokeOnCancellation { transformer.cancel() }
            transformer.start(item, output.path)
        }
    }
