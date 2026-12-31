package hu.csalad.messenger.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import hu.csalad.messenger.MainActivity
import hu.csalad.messenger.R
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Presence
import hu.csalad.messenger.data.directChatId
import hu.csalad.messenger.data.presenceLabel

/** „Szólj, ha elérhető”: értesítés, amikor a várt családtag újra az appban van. */
object OnlineWatch {
    private const val PREFS = "varakozas"
    private const val CHANNEL = "elerheto"
    private const val KEEP_MS = 24 * 60 * 60_000L

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun add(context: Context, uid: String) {
        prefs(context).edit().putLong(uid, System.currentTimeMillis()).apply()
    }

    fun handle(context: Context, me: String, presence: Map<String, Presence>, members: List<Member>) {
        val prefs = prefs(context)
        val now = System.currentTimeMillis()
        for ((uid, value) in prefs.all) {
            val asked = value as? Long ?: continue
            if (now - asked > KEEP_MS) {
                prefs.edit().remove(uid).apply()
                continue
            }
            val state = presence[uid] ?: continue
            if (state.lastSeen <= asked || presenceLabel(state, now) != "Online") continue
            val member = members.firstOrNull { it.uid == uid } ?: continue
            if (!Notifier.canNotify(context)) continue
            prefs.edit().remove(uid).apply()
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Újra elérhető", NotificationManager.IMPORTANCE_HIGH)
            )
            val open = PendingIntent.getActivity(
                context, uid.hashCode(),
                Intent(context, MainActivity::class.java)
                    .putExtra(Notifier.EXTRA_CHAT, directChatId(me, uid))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("${member.name} most elérhető")
                .setContentText("Koppints, és hívd vissza")
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
            runCatching { NotificationManagerCompat.from(context).notify("elerheto_$uid", 0, notification) }
        }
    }
}
