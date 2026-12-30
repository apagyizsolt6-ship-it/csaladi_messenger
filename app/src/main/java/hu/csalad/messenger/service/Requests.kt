package hu.csalad.messenger.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import hu.csalad.messenger.R
import hu.csalad.messenger.data.ASK_WHERE
import hu.csalad.messenger.data.Answer
import hu.csalad.messenger.data.FAMILY_CHAT
import hu.csalad.messenger.data.Images
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.REQUEST_WINDOW_MS
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.replyLabel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/** A névre szóló üzenetek értesítései és emlékeztetői. */
object Requests {
    private const val CHANNEL = "fontos"
    private const val PREFS = "keresek"
    private const val DUE_AHEAD_MS = 30 * 60_000L
    private const val WAIT = "var"
    private const val DUE = "hatarido"
    const val EXTRA_ID = "keres"
    const val EXTRA_STATE = "allapot"

    private fun tag(id: String) = "keres_$id"

    @Synchronized
    fun handle(context: Context, me: String, messages: List<Message>, members: List<Member>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val manager = NotificationManagerCompat.from(context)
        val now = System.currentTimeMillis()
        for (message in messages) {
            val request = message.request ?: continue
            if (message.isPending || now - message.createdAt > REQUEST_WINDOW_MS) continue
            if (message.sender == me) {
                // A küldő a válaszokról kap értesítést
                for ((uid, reply) in request.answers) {
                    val key = "valasz_${message.id}_$uid"
                    if (uid == me || prefs.getString(key, null) == reply.state) continue
                    prefs.edit().putString(key, reply.state).apply()
                    if (now - reply.at > 10 * 60_000L || Notifier.visibleChat == FAMILY_CHAT) continue
                    val name = members.firstOrNull { it.uid == uid }?.name ?: "Családtag"
                    show(
                        context, "valasz_${message.id}_$uid", "$name: ${replyLabel(reply.state)}",
                        message.text, members.firstOrNull { it.uid == uid }, isUrgent = false
                    )
                }
                continue
            }
            if (me !in request.to) continue
            val state = request.answers[me]?.state ?: "new"
            val isOver = message.kind == Kind.DELETED || !request.isOpenFor(me)
            val current = if (isOver) "over" else state
            val key = "allapot_${message.id}"
            val before = prefs.getString(key, null)
            if (before == current) continue
            when (current) {
                "over" -> {
                    manager.cancel(tag(message.id), 0)
                    cancel(context, message.id, WAIT)
                    cancel(context, message.id, DUE)
                }
                "new" -> {
                    if (Notifier.visibleChat != FAMILY_CHAT) {
                        if (!Notifier.canNotify(context)) continue
                        notifyRequest(context, message, members, reminder = false)
                    }
                    if (request.remind > 0) plan(context, message.id, WAIT, request.remind, 1)
                }
                else -> {
                    manager.cancel(tag(message.id), 0)
                    cancel(context, message.id, WAIT)
                    if (current == Answer.LATER) plan(context, message.id, WAIT, 30, 1)
                }
            }
            if (before == null && !isOver && request.due - DUE_AHEAD_MS > now) {
                val minutes = ((request.due - DUE_AHEAD_MS - now) / 60_000).toInt()
                plan(context, message.id, DUE, minutes, 1)
            }
            prefs.edit().putString(key, current).apply()
        }
    }

    fun notifyRequest(context: Context, message: Message, members: List<Member>, reminder: Boolean) {
        val request = message.request ?: return
        val sender = members.firstOrNull { it.uid == message.sender }
        val name = sender?.name ?: "Családtag"
        val title = if (reminder) "⏰ $name kérése még nyitva" else "$name neked írt a közösbe"
        val actions = if (request.ask == ASK_WHERE) emptyList() else listOf(
            Answer.YES to "✅ Megcsinálom",
            Answer.LATER to "⏳ Később",
            Answer.NO to "❌ Nem tudom"
        )
        show(context, tag(message.id), title, message.text, sender, request.urgent) { builder ->
            actions.forEachIndexed { index, (state, label) ->
                val intent = PendingIntent.getBroadcast(
                    context,
                    message.id.hashCode() * 31 + index,
                    Intent(context, AnswerReceiver::class.java)
                        .putExtra(EXTRA_ID, message.id)
                        .putExtra(EXTRA_STATE, state),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(R.drawable.ic_notification, label, intent)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun show(
        context: Context,
        tag: String,
        title: String,
        text: String,
        from: Member?,
        isUrgent: Boolean,
        extra: (NotificationCompat.Builder) -> Unit = {}
    ) {
        if (!Notifier.canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Fontos üzenetek", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 150, 300, 150, 300)
            }
        )
        val open = PendingIntent.getActivity(
            context,
            tag.hashCode(),
            Intent(context, hu.csalad.messenger.MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .putExtra(Notifier.EXTRA_CHAT, FAMILY_CHAT)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setLargeIcon(from?.photo?.let(Images::fromBytes)?.let(Notifier::round))
            .setSubText(if (isUrgent) "🔥 Sürgős" else null)
            .setColor(0xFFE8590C.toInt())
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setAutoCancel(true)
            // A sürgős csendes időben is szól
            .setSilent(!isUrgent && AlertPrefs.isQuietNow(context))
        extra(builder)
        NotificationManagerCompat.from(context).notify(tag, 0, builder.build())
    }

    fun plan(context: Context, id: String, type: String, minutes: Int, round: Int) {
        val request = OneTimeWorkRequestBuilder<RequestReminder>()
            .setInitialDelay(minutes.toLong(), TimeUnit.MINUTES)
            .setInputData(workDataOf("id" to id, "type" to type, "round" to round))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("keres_${type}_$id", ExistingWorkPolicy.REPLACE, request)
    }

    private fun cancel(context: Context, id: String, type: String) {
        WorkManager.getInstance(context).cancelUniqueWork("keres_${type}_$id")
    }
}

class RequestReminder(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!Repo.isConfigured(context)) return Result.success()
        val me = Repo.uid ?: return Result.success()
        val id = inputData.getString("id") ?: return Result.success()
        val type = inputData.getString("type").orEmpty()
        val round = inputData.getInt("round", 1)
        withTimeoutOrNull(60_000) {
            try {
                val message = Repo.fetchMessage(FAMILY_CHAT, id) ?: return@withTimeoutOrNull
                val request = message.request ?: return@withTimeoutOrNull
                if (message.kind == Kind.DELETED || !request.isOpenFor(me)) return@withTimeoutOrNull
                val state = request.answers[me]?.state
                // Aki látta vagy vállalta, azt már nem sürgetjük, csak a határidő előtt
                if (type == "var" && state != null && state != Answer.LATER) return@withTimeoutOrNull
                Requests.notifyRequest(context, message, Repo.membersFlow().first(), reminder = true)
                if (type == "var" && round < 3) {
                    val minutes = if (state == Answer.LATER) 30 else request.remind
                    if (minutes > 0) Requests.plan(context, id, type, minutes, round + 1)
                }
            } catch (e: com.google.firebase.FirebaseException) {
                Log.w("RequestReminder", "Az emlékeztető nem sikerült", e)
            }
        }
        return Result.success()
    }
}

/** Az értesítés válaszgombjai. */
class AnswerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(Requests.EXTRA_ID) ?: return
        val state = intent.getStringExtra(Requests.EXTRA_STATE) ?: return
        if (!Repo.isConfigured(context) || Repo.uid == null) return
        Repo.answer(id, state)
        NotificationManagerCompat.from(context).cancel("keres_$id", 0)
    }
}
