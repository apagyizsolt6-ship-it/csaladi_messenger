package hu.csalad.messenger.call

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import hu.csalad.messenger.R
import hu.csalad.messenger.data.GroupPeer
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.activePeers
import hu.csalad.messenger.service.Notifier
import hu.csalad.messenger.service.Ringer
import hu.csalad.messenger.service.Sounds

/** A futó családi hívás és a csengetés. */
object GroupCalls {
    const val EXTRA_VIDEO = "video"
    const val EXTRA_JOIN = "join"
    private const val CHANNEL = "csaladi_hivas"
    private const val OWN_CHANNEL = "csaladi_hivas_sajat"
    private const val ID = 5

    var session: GroupSession? = null
    private var hasRung = false

    val isRunning get() = session?.isOver == false

    fun intent(context: Context, isVideo: Boolean, join: Boolean = true): Intent =
        Intent(context, GroupCallActivity::class.java)
            .putExtra(EXTRA_VIDEO, isVideo)
            .putExtra(EXTRA_JOIN, join)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** A háttérszolgáltatás hívja: az első résztvevőnél csenget. */
    @SuppressLint("MissingPermission")
    fun onRoom(context: Context, me: String, peers: List<GroupPeer>, members: List<Member>) {
        val active = activePeers(peers, me, System.currentTimeMillis())
        if (active.isEmpty()) {
            hasRung = false
            stopRinging(context)
            return
        }
        if (hasRung || isRunning || Calls.session?.phase?.let { it != Phase.FINISHED } == true) return
        hasRung = true
        if (!Notifier.canNotify(context)) return

        val first = active.first()
        val name = members.firstOrNull { it.uid == first.uid }?.name ?: "Valaki"
        val own = Sounds.ringtoneFor(context, first.uid)
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            if (own == null) CHANNEL else OWN_CHANNEL,
            if (own == null) "Családi hívás" else "Családi hívás saját hanggal",
            NotificationManager.IMPORTANCE_HIGH
        )
        if (own == null) {
            channel.setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build()
            )
            channel.enableVibration(true)
        } else {
            channel.setSound(null, null)
            channel.enableVibration(false)
        }
        manager.createNotificationChannel(channel)

        val screen = intent(context, first.isVideo, join = false)
        val open = PendingIntent.getActivity(
            context, 40, screen, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (first.isVideo) "Családi videóhívás" else "Családi hívás")
            .setContentText("$name hív – koppints a csatlakozáshoz")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setTimeoutAfter(45_000)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .build()
        notification.flags = notification.flags or android.app.Notification.FLAG_INSISTENT
        NotificationManagerCompat.from(context).notify(ID, notification)
        if (own != null) {
            val key = if (Sounds.chosen(context, first.uid) != null) first.uid else Sounds.EVERYONE
            Ringer.ring(context.applicationContext, own, key)
        }
    }

    fun stopRinging(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        val ringing = context.getSystemService(NotificationManager::class.java)
            .activeNotifications.any { it.id == ID && it.tag == null }
        if (ringing) {
            manager.cancel(ID)
            Ringer.stop()
        }
    }
}
