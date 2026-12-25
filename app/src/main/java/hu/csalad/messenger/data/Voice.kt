package hu.csalad.messenger.data

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** Ennyi biztosan belefér egy Firestore-dokumentumba (1 MiB). */
const val MAX_VOICE_MS = 180_000L

class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    val elapsedMs: Long get() = SystemClock.elapsedRealtime() - startedAt

    fun start() {
        cancel()
        val target = File(context.cacheDir, "felvetel.m4a")
        @Suppress("DEPRECATION")
        val created =
            if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        try {
            created.setAudioSource(MediaRecorder.AudioSource.MIC)
            created.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            created.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            created.setAudioChannels(1)
            created.setAudioSamplingRate(44_100)
            created.setAudioEncodingBitRate(32_000)
            created.setOutputFile(target.path)
            created.prepare()
            created.start()
        } catch (e: Exception) {
            created.release()
            throw e
        }
        recorder = created
        file = target
        startedAt = SystemClock.elapsedRealtime()
    }

    /** A felvétel bájtjai és hossza; null, ha túl rövid volt. */
    fun finish(): Pair<ByteArray, Long>? {
        val active = recorder ?: return null
        val target = file ?: return null
        val duration = elapsedMs
        recorder = null
        return try {
            active.stop()
            if (duration < 700) null else target.readBytes() to duration
        } catch (e: RuntimeException) {
            null // A stop() hibát dob, ha még nem volt hangadat
        } finally {
            active.release()
            target.delete()
        }
    }

    fun cancel() {
        recorder?.release()
        recorder = null
        file?.delete()
    }
}

/** Egyszerre egy hangüzenetet játszik le. */
class VoicePlayer {
    private var player: MediaPlayer? = null

    var playingId by mutableStateOf<String?>(null)
        private set

    /** Lejátszási sebesség: 1×, 1,5× vagy 2×. */
    var speed by mutableStateOf(1f)
        private set

    fun nextSpeed() {
        speed = when (speed) {
            1f -> 1.5f
            1.5f -> 2f
            else -> 1f
        }
        player?.let { applySpeed(it) }
    }

    private fun applySpeed(target: MediaPlayer) {
        runCatching { target.playbackParams = target.playbackParams.setSpeed(speed) }
    }

    fun toggle(id: String, file: File) {
        val wasPlaying = playingId == id
        stop()
        if (wasPlaying) return
        val created = MediaPlayer()
        try {
            created.setDataSource(file.path)
            created.setOnCompletionListener { stop() }
            created.prepare()
            created.start()
            applySpeed(created)
        } catch (e: Exception) {
            created.release()
            throw e
        }
        player = created
        playingId = id
    }

    fun stop() {
        player?.release()
        player = null
        playingId = null
    }
}
