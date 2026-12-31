package hu.csalad.messenger.service

import hu.csalad.messenger.data.Options
import hu.csalad.messenger.data.isNudge
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import hu.csalad.messenger.MainActivity
import hu.csalad.messenger.R
import hu.csalad.messenger.data.Chat
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.SOS_PREFIX
import hu.csalad.messenger.data.isAlert

/** SOS és telefonkeresés: az ébresztő hangerején szól, ezért némított telefonon is hallható. */
object Alerts {
    private const val CHANNEL = "riasztas"
    private const val ID = 77
    private const val PREFS = "riasztasok"
    private const val LENGTH_MS = 60_000L

    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var oldVolume: Int? = null
    private var app: Context? = null
    private val timeout = Runnable { app?.let(::stop) }

    fun handle(context: Context, me: String, chats: List<Chat>, members: List<Member>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        for (chat in chats) {
            if (isNudge(chat.lastText, chat.lastSender, chat.lastAt, me, now) &&
                chat.lastAt > prefs.getLong(chat.id, 0) && !Options.isMuted(chat.id)
            ) {
                prefs.edit().putLong(chat.id, chat.lastAt).apply()
                buzz(context)
                continue
            }
            if (!isAlert(chat.lastText, chat.lastSender, chat.lastAt, me, now)) continue
            if (chat.lastAt <= prefs.getLong(chat.id, 0)) continue
            prefs.edit().putLong(chat.id, chat.lastAt).apply()
            val name = members.firstOrNull { it.uid == chat.lastSender }?.name?.ifBlank { null } ?: "Valaki"
            val title = if (chat.lastText.startsWith(SOS_PREFIX)) "🆘 $name segítséget kér!"
            else "📢 $name keresi ezt a telefont"
            main.post { start(context.applicationContext, chat.id, title) }
        }
    }

    /** Három rövid rezzenés, némított telefonon is. */
    @Suppress("DEPRECATION")
    private fun buzz(context: Context) {
        runCatching {
            context.getSystemService(Vibrator::class.java)?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 250, 150, 250, 150, 500), -1),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            )
        }
    }

    private fun start(context: Context, chatId: String, title: String) {
        stop(context)
        app = context
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val audio = context.getSystemService(AudioManager::class.java)
        runCatching {
            oldVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            audio.setStreamVolume(
                AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0
            )
        }
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            player = MediaPlayer().apply {
                setAudioAttributes(attributes)
                setDataSource(context, uri)
                isLooping = true
                prepare()
                start()
            }
        }
        runCatching {
            @Suppress("DEPRECATION")
            vibrator = context.getSystemService(Vibrator::class.java)?.apply {
                vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 400), 0), attributes)
            }
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "SOS és telefonkeresés", NotificationManager.IMPORTANCE_HIGH)
                .apply { setSound(null, null) }
        )
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(
            context, ID,
            Intent(context, MainActivity::class.java)
                .putExtra(Notifier.EXTRA_CHAT, chatId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            flags
        )
        val silence = PendingIntent.getBroadcast(
            context, ID, Intent(context, AlarmStopReceiver::class.java), flags
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText("Koppints a megnyitáshoz")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(open)
            .setDeleteIntent(silence)
            .addAction(0, "Leállítás", silence)
            .build()
        if (Notifier.canNotify(context)) {
            runCatching { NotificationManagerCompat.from(context).notify(ID, notification) }
        }
        main.postDelayed(timeout, LENGTH_MS)
    }

    fun stop(context: Context) {
        main.removeCallbacks(timeout)
        runCatching { player?.stop() }
        player?.release()
        player = null
        vibrator?.cancel()
        vibrator = null
        oldVolume?.let { volume ->
            runCatching {
                context.getSystemService(AudioManager::class.java)
                    .setStreamVolume(AudioManager.STREAM_ALARM, volume, 0)
            }
        }
        oldVolume = null
        NotificationManagerCompat.from(context).cancel(ID)
    }
}

class AlarmStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Alerts.stop(context)
}
