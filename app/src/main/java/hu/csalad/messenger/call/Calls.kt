package hu.csalad.messenger.call

import hu.csalad.messenger.service.Sounds
import hu.csalad.messenger.service.Ringer
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Images
import android.widget.RemoteViews
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import hu.csalad.messenger.R
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.service.AlertPrefs
import hu.csalad.messenger.service.Notifier

/** A futó hívás és a bejövő hívás értesítése. */
object Calls {
    const val EXTRA_PEER = "peer"
    const val EXTRA_NAME = "name"
    const val EXTRA_VIDEO = "video"
    const val EXTRA_CALL_ID = "callId"
    const val EXTRA_INCOMING = "incoming"
    const val EXTRA_ACCEPT = "accept"

    private const val CHANNEL = "hivasok"
    private const val TAG = "hivas"
    // Saját csengőhangnál az értesítés néma, a hangot az app játssza le
    private const val OWN_CHANNEL = "sajat_hivasok"
    private const val ID = 2

    /** A képernyőtől függetlenül él, amíg a hívás tart. */
    var session: CallSession? = null

    private var rungFor: String? = null

    fun intent(
        context: Context,
        peer: String,
        name: String,
        isVideo: Boolean,
        callId: String = "",
        isIncoming: Boolean = false
    ): Intent = Intent(context, CallActivity::class.java)
        .putExtra(EXTRA_PEER, peer)
        .putExtra(EXTRA_NAME, name)
        .putExtra(EXTRA_VIDEO, isVideo)
        .putExtra(EXTRA_CALL_ID, callId)
        .putExtra(EXTRA_INCOMING, isIncoming)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Az értesítési csatorna hangja utólag nem írható át, ezért minden csengőhang
     * külön csatornát kap, a régit pedig törli.
     */
    fun createChannel(context: Context) {
        val chosen = AlertPrefs.ringtone(context)
        val id = channelId(chosen)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notificationChannels
            .filter { it.id.startsWith(CHANNEL) && it.id != id }
            .forEach { manager.deleteNotificationChannel(it.id) }
        val channel = NotificationChannel(id, "Hívások", NotificationManager.IMPORTANCE_HIGH)
        val sound = when {
            chosen == null -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            chosen.isEmpty() -> null
            else -> Uri.parse(chosen)
        }
        channel.setSound(
            sound,
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build()
        )
        channel.enableVibration(true)
        channel.vibrationPattern = longArrayOf(0, 800, 600, 800)
        manager.createNotificationChannel(channel)
    }

    private fun channelId(ringtone: String?) =
        if (ringtone == null) CHANNEL else "${CHANNEL}_${ringtone.hashCode()}"

    /** A háttérszolgáltatás hívja minden változásnál. */
    @SuppressLint("MissingPermission")
    fun onIncoming(context: Context, call: CallDoc?, members: List<Member>) {
        if (call == null || !call.isRinging()) {
            stopRinging(context)
            return
        }
        if (call.callId == rungFor || session?.phase?.let { it != Phase.FINISHED } == true || GroupCalls.isRunning) return
        rungFor = call.callId
        if (!Notifier.canNotify(context)) return

        val caller = members.firstOrNull { it.uid == call.caller }
        val name = caller?.name ?: "Családtag"
        val face = caller?.photo?.let(Images::fromBytes)?.let(Notifier::round)
        val text = if (call.isVideo) "Bejövő videóhívás" else "Bejövő hívás"
        val screen = intent(context, call.caller, name, call.isVideo, call.callId, isIncoming = true)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(context, 10, screen, flags)
        val accept = PendingIntent.getActivity(
            context, 11, Intent(screen).putExtra(EXTRA_ACCEPT, true), flags
        )
        val decline = PendingIntent.getBroadcast(
            context, 12, Intent(context, DeclineReceiver::class.java), flags
        )
        // Saját elrendezés: így a hívó képe látszik, a gombok pedig pirosak és zöldek
        fun view(layout: Int) = RemoteViews(context.packageName, layout).apply {
            if (face != null) setImageViewBitmap(R.id.call_photo, face)
            else setImageViewResource(R.id.call_photo, R.mipmap.ic_launcher)
            setTextViewText(R.id.call_name, name)
            setOnClickPendingIntent(R.id.call_decline, decline)
            setOnClickPendingIntent(R.id.call_accept, accept)
        }
        val small = view(R.layout.call_small)
        val big = view(R.layout.call_big).apply { setTextViewText(R.id.call_text, text) }
        val own = Sounds.ringtoneFor(context, call.caller)
        if (own != null) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(OWN_CHANNEL, "Hívások saját hanggal", NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        setSound(null, null)
                        enableVibration(false)
                    }
            )
        }
        val channel = if (own != null) OWN_CHANNEL else channelId(AlertPrefs.ringtone(context))
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(name)
            .setContentText(text)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(small)
            .setCustomHeadsUpContentView(big)
            .setCustomBigContentView(big)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setTimeoutAfter(45_000)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .build()
        // Amíg nem reagál valaki, ismétlődjön a csengőhang
        notification.flags = notification.flags or android.app.Notification.FLAG_INSISTENT
        NotificationManagerCompat.from(context).notify(TAG, ID, notification)
        if (own != null) {
            val key = if (Sounds.chosen(context, call.caller) != null) call.caller else Sounds.EVERYONE
            Ringer.ring(context.applicationContext, own, key)
        }
    }

    fun stopRinging(context: Context) {
        Ringer.stop()
        NotificationManagerCompat.from(context).cancel(TAG, ID)
    }
}

class DeclineReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Calls.stopRinging(context)
        val me = Repo.uid ?: return
        val active = Calls.session
        if (active != null && active.phase == Phase.INCOMING) active.hangUp() else Signaling.end(me)
    }
}

/** Hívás közben ez engedi, hogy a mikrofon és a kamera háttérben is működjön. */
class CallService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isForeground = false
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val isVideo = intent?.getBooleanExtra(Calls.EXTRA_VIDEO, false) == true
        val screen =
            if (intent?.getBooleanExtra("csoport", false) == true) GroupCallActivity::class.java
            else CallActivity::class.java
        val back = PendingIntent.getActivity(
            this, 13,
            Intent(this, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, "kapcsolat")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Hívás folyamatban")
            .setContentText("Koppints a visszatéréshez")
            .setContentIntent(back)
            .setOngoing(true)
            .build()
        try {
            val type = if (Build.VERSION.SDK_INT >= 30) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                    if (isVideo) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0
            } else {
                0
            }
            ServiceCompat.startForeground(this, 3, notification, type)
            isForeground = true
            if (stopRequested) stopSelf()
        } catch (e: Exception) {
            Log.w("CallService", "Nem indítható", e)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    companion object {
        private var isForeground = false
        private var stopRequested = false

        fun start(context: Context, isVideo: Boolean, isGroup: Boolean = false) {
            stopRequested = false
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, CallService::class.java)
                        .putExtra(Calls.EXTRA_VIDEO, isVideo)
                        .putExtra("csoport", isGroup)
                )
            }
        }

        fun stop(context: Context) {
            // Előtérbe lépés előtt leállítva az Android bezárná az appot
            if (isForeground) context.stopService(Intent(context, CallService::class.java))
            else stopRequested = true
        }
    }
}
