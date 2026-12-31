package hu.csalad.messenger.service

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.VibrationEffect
import android.os.Vibrator
import hu.csalad.messenger.data.TuneGroup
import hu.csalad.messenger.data.tune
import hu.csalad.messenger.data.wav
import java.io.File
import java.io.IOException

/** Kinek milyen hangja van; csak ezen a telefonon érvényes. */
object Sounds {
    /** Mindenki más, akinek nincs külön beállítása. */
    const val EVERYONE = "*"
    /** A telefonról választott saját zene. */
    const val OWN = "sajat"
    private const val MAX_BYTES = 25L * 1024 * 1024

    private fun prefs(context: Context) = context.getSharedPreferences("csengok", Context.MODE_PRIVATE)

    fun chosen(context: Context, key: String): String? = prefs(context).getString("h_$key", null)

    fun choose(context: Context, key: String, id: String?) {
        prefs(context).edit().apply { if (id == null) remove("h_$key") else putString("h_$key", id) }.apply()
    }

    fun message(context: Context, key: String): String? = prefs(context).getString("u_$key", null)

    fun setMessage(context: Context, key: String, id: String?) {
        prefs(context).edit().apply { if (id == null) remove("u_$key") else putString("u_$key", id) }.apply()
    }

    fun ringtoneFor(context: Context, uid: String): String? = chosen(context, uid) ?: chosen(context, EVERYONE)
    fun messageFor(context: Context, uid: String): String? = message(context, uid) ?: message(context, EVERYONE)

    fun fades(context: Context) = prefs(context).getBoolean("fokozatos", true)
    fun setFades(context: Context, on: Boolean) = prefs(context).edit().putBoolean("fokozatos", on).apply()
    fun vibrates(context: Context) = prefs(context).getBoolean("rezges", true)
    fun setVibrates(context: Context, on: Boolean) = prefs(context).edit().putBoolean("rezges", on).apply()

    /** A saját zene kiválasztott szakasza ezredmásodpercben; a 0 vég a zene végét jelenti. */
    fun segment(context: Context, key: String): Pair<Int, Int> =
        prefs(context).getInt("tol_$key", 0) to prefs(context).getInt("ig_$key", 0)

    fun setSegment(context: Context, key: String, from: Int, to: Int) {
        prefs(context).edit().putInt("tol_$key", from).putInt("ig_$key", to).apply()
    }

    fun ownName(context: Context, key: String): String? = prefs(context).getString("nev_$key", null)

    fun ownFile(context: Context, key: String) =
        File(context.filesDir, "hangok/${if (key == EVERYONE) "mindenki" else key}")

    /** A kiválasztott zene másolata megmarad akkor is, ha az eredetit törlik. */
    fun importOwn(context: Context, key: String, uri: Uri, name: String) {
        val target = ownFile(context, key).apply { parentFile?.mkdirs() }
        val temp = File(context.cacheDir, "uj_hang")
        context.contentResolver.openInputStream(uri)?.use { input ->
            temp.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_BYTES) throw IOException("Legfeljebb 25 MB-os zene lehet.")
                    out.write(buffer, 0, read)
                }
            }
        } ?: throw IOException("A zene nem olvasható.")
        temp.copyTo(target, overwrite = true)
        temp.delete()
        prefs(context).edit().putString("nev_$key", name).putInt("tol_$key", 0).putInt("ig_$key", 0).apply()
        choose(context, key, OWN)
    }

    /** A hang fájlja; a beépítetteket első használatkor állítja elő. */
    fun file(context: Context, id: String, key: String): File? {
        if (id == OWN) return ownFile(context, key).takeIf { it.exists() }
        val found = tune(id) ?: return null
        val file = File(context.cacheDir, "dallamok/${found.id}_${found.notes.hashCode()}.wav")
        if (!file.exists()) {
            file.parentFile?.mkdirs()
            file.writeBytes(wav(found))
        }
        return file
    }

    fun label(context: Context, key: String, id: String?): String = when (id) {
        null -> "A telefon alap hangja"
        OWN -> ownName(context, key) ?: "Saját zene"
        else -> tune(id)?.name ?: "A telefon alap hangja"
    }

    fun isMessage(id: String) = tune(id)?.group == TuneGroup.MESSAGE
}

/** Hang lejátszása: csengetéshez, üzenetjelzéshez és meghallgatáshoz. */
object Ringer {
    private const val RING_MS = 45_000L
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var from = 0
    private var to = 0
    private var volume = 1f

    private val watch = object : Runnable {
        override fun run() {
            val active = player ?: return
            runCatching {
                if (to > from && active.currentPosition >= to) active.seekTo(from)
                if (volume < 1f) {
                    volume = (volume + 0.04f).coerceAtMost(1f)
                    active.setVolume(volume, volume)
                }
            }
            main.postDelayed(this, 200)
        }
    }
    private val timeout = Runnable { stop() }

    /** Bejövő hívás csengetése; néma és rezgő módban nem szól. */
    fun ring(context: Context, id: String, key: String) = main.post {
        stop()
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio.ringerMode != AudioManager.RINGER_MODE_SILENT && Sounds.vibrates(context)) {
            runCatching {
                @Suppress("DEPRECATION")
                vibrator = context.getSystemService(Vibrator::class.java)?.apply {
                    vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0), attributes(true))
                }
            }
        }
        if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            start(context, id, key, attributes(true), loop = true, fade = Sounds.fades(context))
        }
        main.postDelayed(timeout, RING_MS)
    }

    /** Egyszeri rövid jelzés új üzenetnél. */
    fun notice(context: Context, id: String, key: String) = main.post {
        val audio = context.getSystemService(AudioManager::class.java)
        if (player == null && audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            start(context, id, key, attributes(false), loop = false, fade = false)
        }
    }

    fun preview(context: Context, id: String, key: String) {
        stop()
        start(
            context, id, key,
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build(),
            loop = false, fade = false
        )
    }

    private fun attributes(isRing: Boolean) = AudioAttributes.Builder()
        .setUsage(
            if (isRing) AudioAttributes.USAGE_NOTIFICATION_RINGTONE
            else AudioAttributes.USAGE_NOTIFICATION
        )
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun start(
        context: Context,
        id: String,
        key: String,
        attributes: AudioAttributes,
        loop: Boolean,
        fade: Boolean
    ) {
        runCatching {
            val file = Sounds.file(context, id, key) ?: return
            val segment = if (id == Sounds.OWN) Sounds.segment(context, key) else 0 to 0
            from = segment.first
            to = segment.second
            volume = if (fade) 0.15f else 1f
            player = MediaPlayer().apply {
                setAudioAttributes(attributes)
                setDataSource(file.path)
                prepare()
                setVolume(volume, volume)
                setOnCompletionListener {
                    if (loop) {
                        seekTo(from)
                        start()
                    } else {
                        stop()
                    }
                }
                if (from > 0) seekTo(from)
                start()
            }
            // Meghallgatásnál és jelzésnél a szakasz végén álljon meg
            if (!loop && to > from) main.postDelayed(timeout, (to - from).toLong())
            main.post(watch)
        }
    }

    fun stop() {
        main.removeCallbacks(watch)
        main.removeCallbacks(timeout)
        runCatching { player?.stop() }
        player?.release()
        player = null
        vibrator?.cancel()
        vibrator = null
    }
}
