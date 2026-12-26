package hu.csalad.messenger.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import hu.csalad.messenger.MainActivity
import hu.csalad.messenger.R
import hu.csalad.messenger.data.Chat
import hu.csalad.messenger.data.FAMILY_CHAT
import hu.csalad.messenger.data.Options
import hu.csalad.messenger.data.Vibe

object Notifier {
    const val EXTRA_CHAT = "chatId"
    const val KEY_REPLY = "valasz"
    const val SERVICE_ID = 1
    const val MESSAGES = "uzenetek"
    private const val SERVICE = "kapcsolat"
    private const val PREFS = "ertesitesek"

    /** Az éppen képernyőn lévő csevegés; arról nem kell értesítés. */
    @Volatile
    var visibleChat: String? = null

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(MESSAGES, "Üzenetek", NotificationManager.IMPORTANCE_HIGH)
        )
        manager.createNotificationChannel(
            NotificationChannel(SERVICE, "Háttérkapcsolat", NotificationManager.IMPORTANCE_MIN)
        )
    }

    fun serviceNotification(context: Context): Notification =
        NotificationCompat.Builder(context, SERVICE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Figyelem az új üzeneteket")
            .setContentIntent(openIntent(context, null))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .build()

    /** Minden új, olvasatlan üzenetről egyszer szól; az olvasottakét leveszi. */
    @SuppressLint("MissingPermission")
    @Synchronized
    fun handle(context: Context, me: String, chats: List<Chat>, names: Map<String, String>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val manager = NotificationManagerCompat.from(context)
        for (chat in chats) {
            if (!chat.isUnreadFor(me) || visibleChat == chat.id) {
                manager.cancel(chat.id, 0)
                continue
            }
            if (chat.lastAt <= prefs.getLong(chat.id, 0)) continue
            if (!canNotify(context)) continue

            val sender = names[chat.lastSender] ?: "Új üzenet"
            manager.notify(
                chat.id, 0,
                NotificationCompat.Builder(context, channelFor(context, chat.lastSender))
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(if (chat.id == FAMILY_CHAT) "$sender · Család" else sender)
                    .setContentText(chat.lastText)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(chat.lastText))
                    .setWhen(chat.lastAt)
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setAutoCancel(true)
                    .setContentIntent(openIntent(context, chat.id))
                    .addAction(replyAction(context, chat.id))
                    // Csendes időben is megjelenik, csak nem ad hangot és nem rezeg
                    .setSilent(AlertPrefs.isQuietNow(context))
                    .build()
            )
            prefs.edit().putLong(chat.id, chat.lastAt).apply()
        }
    }

    /**
     * Android 8 óta a rezgés a csatornához tartozik, ezért minden mintának saját csatornája van.
     * A hangot az „Üzenetek” csatornáról veszi át; ha az megváltozik, a csatorna is újra készül.
     */
    private fun channelFor(context: Context, sender: String): String {
        val vibe = Options.vibe(sender)
        val pattern = vibe.pattern ?: return MESSAGES
        val manager = context.getSystemService(NotificationManager::class.java)
        val base = manager.getNotificationChannel(MESSAGES) ?: return MESSAGES
        val prefix = "rezges_${vibe.name}_"
        val id = prefix + "${base.sound}|${base.importance}".hashCode()
        if (manager.getNotificationChannel(id) == null) {
            manager.notificationChannels.filter { it.id.startsWith(prefix) }
                .forEach { manager.deleteNotificationChannel(it.id) }
            manager.createNotificationChannel(
                NotificationChannel(id, "Üzenetek: ${vibe.label}", base.importance).apply {
                    setSound(base.sound, base.audioAttributes)
                    enableVibration(vibe != Vibe.NONE)
                    if (vibe != Vibe.NONE) vibrationPattern = pattern
                }
            )
        }
        return id
    }

    private fun replyAction(context: Context, chatId: String): NotificationCompat.Action {
        val input = RemoteInput.Builder(KEY_REPLY).setLabel("Válasz").build()
        // A rendszernek bele kell tudnia írni a begépelt szöveget, ezért módosítható
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val intent = PendingIntent.getBroadcast(
            context,
            chatId.hashCode(),
            Intent(context, ReplyReceiver::class.java).putExtra(EXTRA_CHAT, chatId),
            flags
        )
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, "Válasz", intent)
            .addRemoteInput(input)
            .setAllowGeneratedReplies(false)
            .build()
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

    private fun openIntent(context: Context, chatId: String?): PendingIntent =
        PendingIntent.getActivity(
            context,
            chatId.hashCode(),
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_CHAT, chatId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
