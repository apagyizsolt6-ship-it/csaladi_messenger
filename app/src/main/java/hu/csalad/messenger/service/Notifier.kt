package hu.csalad.messenger.service

import hu.csalad.messenger.data.parseCallRecord
import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import hu.csalad.messenger.MainActivity
import hu.csalad.messenger.R
import hu.csalad.messenger.data.Chat
import hu.csalad.messenger.data.FAMILY_CHAT
import hu.csalad.messenger.data.Images
import hu.csalad.messenger.data.Member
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
    fun handle(context: Context, me: String, chats: List<Chat>, members: List<Member>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val manager = NotificationManagerCompat.from(context)
        for (chat in chats) {
            if (!chat.isUnreadFor(me) || visibleChat == chat.id) {
                manager.cancel(chat.id, 0)
                continue
            }
            if (chat.lastAt <= prefs.getLong(chat.id, 0)) continue
            // A lezajlott hívás bejegyzéséről nem kell külön szólni
            if (parseCallRecord(chat.lastText)?.duration != null) continue
            if (!canNotify(context)) continue
            // A nekem címzett kérésről külön, kiemelt értesítés szól
            if (chat.id == FAMILY_CHAT && chat.lastToAt == chat.lastAt && me in chat.lastTo) {
                prefs.edit().putLong(chat.id, chat.lastAt).apply()
                continue
            }
            // Némított csevegésről nem szólunk, utólag sem
            if (Options.isMuted(chat.id)) {
                prefs.edit().putLong(chat.id, chat.lastAt).apply()
                continue
            }

            val member = members.firstOrNull { it.uid == chat.lastSender }
            val sender = member?.name?.ifBlank { null } ?: "Új üzenet"
            val face = member?.photo?.let(Images::fromBytes)?.let(::round)
            val person = Person.Builder()
                .setName(sender)
                .setKey(chat.lastSender)
                .setIcon(face?.let(IconCompat::createWithBitmap))
                .build()
            val myName = members.firstOrNull { it.uid == me }?.name?.ifBlank { null } ?: "Én"
            // Beszélgetés-értesítés: így a rendszer a küldő arcát teszi az app ikonja helyére
            val style = NotificationCompat.MessagingStyle(Person.Builder().setName(myName).build())
                .addMessage(chat.lastText, chat.lastAt, person)
            if (chat.id == FAMILY_CHAT) {
                style.setConversationTitle("Család").setGroupConversation(true)
            }
            val shortcutId = conversation(context, chat.id, person)
            val sound = Sounds.messageFor(context, chat.lastSender)
            if (sound != null && !AlertPrefs.isQuietNow(context)) {
                val key = if (Sounds.message(context, chat.lastSender) != null) chat.lastSender
                else Sounds.EVERYONE
                Ringer.notice(context.applicationContext, sound, key)
            }
            manager.notify(
                chat.id, 0,
                NotificationCompat.Builder(
                    context,
                    if (sound == null) channelFor(context, chat.lastSender)
                    else silentChannel(context, chat.lastSender)
                )
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(if (chat.id == FAMILY_CHAT) "$sender · Család" else sender)
                    .setContentText(chat.lastText)
                    .setStyle(style)
                    .setShortcutId(shortcutId)
                    // Ahol a gyártó felülete nem a beszélgetés-nézetet használja, ott is látszik a kép
                    .setLargeIcon(face)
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

    /** Saját üzenethangnál a csatorna néma, de a beállított rezgés megmarad. */
    private fun silentChannel(context: Context, sender: String): String {
        val vibe = Options.vibe(sender)
        val id = "sajat_uzenet_${vibe.name}"
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(id, "Üzenetek saját hanggal", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(vibe != Vibe.NONE)
                vibe.pattern?.let { if (vibe != Vibe.NONE) vibrationPattern = it }
            }
        )
        return id
    }

    /** A beszélgetéshez tartozó parancsikon; az Android ettől kezeli beszélgetésként. */
    private fun conversation(context: Context, chatId: String, person: Person): String {
        val id = "beszelgetes_$chatId"
        val name = if (chatId == FAMILY_CHAT) "Család" else person.name ?: "Csevegés"
        val shortcut = ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(name)
            .setLongLived(true)
            .setPerson(person)
            .setIntent(
                Intent(context, MainActivity::class.java)
                    .setAction(Intent.ACTION_VIEW)
                    .putExtra(EXTRA_CHAT, chatId)
            )
        person.icon?.let { shortcut.setIcon(it) }
        // Ha a telefon nem engedi, az értesítés parancsikon nélkül is megjelenik
        runCatching { ShortcutManagerCompat.pushDynamicShortcut(context, shortcut.build()) }
        return id
    }

    /** A profilképet kör alakúra vágja. */
    fun round(source: Bitmap): Bitmap {
        val side = minOf(source.width, source.height)
        val result = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        Canvas(result).drawCircle(side / 2f, side / 2f, side / 2f, paint)
        return result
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
