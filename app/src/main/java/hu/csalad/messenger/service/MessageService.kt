package hu.csalad.messenger.service

import hu.csalad.messenger.call.GroupSignaling
import hu.csalad.messenger.call.GroupCalls
import hu.csalad.messenger.data.FAMILY_CHAT
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import hu.csalad.messenger.call.Calls
import hu.csalad.messenger.call.Signaling
import hu.csalad.messenger.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * Nyitva tartja a kapcsolatot, így külön szerver nélkül is azonnal jön értesítés.
 * (A Firebase saját push-küldése fizetős csomagot vagy szervert igényelne.)
 */
class MessageService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var callJob: Job? = null
    private var requestJob: Job? = null
    private var onlineJob: Job? = null
    private var groupJob: Job? = null
    private var watchedUid: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(
                this,
                Notifier.SERVICE_ID,
                Notifier.serviceNotification(this),
                if (Build.VERSION.SDK_INT >= 34) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                } else {
                    0
                }
            )
        } catch (e: Exception) {
            Log.w(TAG, "A háttérkapcsolat most nem indítható", e)
            stopSelf()
            return START_NOT_STICKY
        }

        val me = if (Repo.isConfigured(this)) Repo.uid else null
        if (me == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (me != watchedUid || job?.isActive != true) {
            watchedUid = me
            job?.cancel()
            job = scope.launch {
                combine(Repo.chatsFlow(me), Repo.membersFlow()) { chats, members ->
                    chats to members
                }.collect { (chats, members) ->
                    Notifier.handle(this@MessageService, me, chats, members)
                    Alerts.handle(this@MessageService, me, chats, members)
                    HomeBadge.refresh(this@MessageService, me, chats)
                    launch { AutoSave.handle(this@MessageService, me, chats) }
                }
            }
            requestJob?.cancel()
            requestJob = scope.launch {
                combine(
                    Repo.messagesFlow(FAMILY_CHAT, REQUEST_LIMIT),
                    Repo.membersFlow()
                ) { messages, members -> messages to members }
                    .collect { (messages, members) ->
                        Requests.handle(this@MessageService, me, messages, members)
                    }
            }
            onlineJob?.cancel()
            onlineJob = scope.launch {
                combine(Repo.allPresenceFlow(), Repo.membersFlow()) { presence, members ->
                    presence to members
                }.collect { (presence, members) ->
                    OnlineWatch.handle(this@MessageService, me, presence, members)
                }
            }
            groupJob?.cancel()
            groupJob = scope.launch(Dispatchers.Main) {
                combine(GroupSignaling.peersFlow(), Repo.membersFlow()) { peers, members ->
                    peers to members
                }.collect { (peers, members) ->
                    GroupCalls.onRoom(this@MessageService, me, peers, members)
                }
            }
            callJob?.cancel()
            callJob = scope.launch(Dispatchers.Main) {
                combine(Signaling.incoming(me), Repo.membersFlow()) { call, members ->
                    call to members
                }.collect { (call, members) ->
                    Calls.onIncoming(this@MessageService, call, members)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "MessageService"
        private const val WORK = "uzenetfigyelo"

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(
                    context, Intent(context, MessageService::class.java)
                )
            } catch (e: Exception) {
                // Háttérből az Android megtilthatja; ilyenkor a negyedórás ellenőrzés marad
                Log.w(TAG, "A háttérkapcsolat most nem indítható", e)
            }
        }

        fun enable(context: Context) {
            start(context)
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CheckWorker>(15, TimeUnit.MINUTES).build()
            )
        }

        fun disable(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK)
            context.stopService(Intent(context, MessageService::class.java))
        }
    }
}

/** Ennyi legutóbbi családi üzenetben keresünk névre szólót. */
private const val REQUEST_LIMIT = 60

/** Biztonsági háló, ha a telefon leállította a háttérkapcsolatot. */
class CheckWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!Repo.isConfigured(context)) return Result.success()
        val me = Repo.uid ?: return Result.success()
        MessageService.start(context)
        withTimeoutOrNull(60_000) {
            try {
                val chats = Repo.fetchChats(me)
                HomeBadge.refresh(context, me, chats)
                Alerts.handle(context, me, chats, Repo.membersFlow().first())
                AutoSave.handle(context, me, chats)
                Requests.handle(
                    context, me,
                    Repo.recentMessages(FAMILY_CHAT, REQUEST_LIMIT),
                    Repo.membersFlow().first()
                )
                if (chats.any { it.isUnreadFor(me) }) {
                    Notifier.handle(context, me, chats, Repo.membersFlow().first())
                }
            } catch (e: com.google.firebase.FirebaseException) {
                Log.w("CheckWorker", "Az ellenőrzés nem sikerült", e)
            }
        }
        return Result.success()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Repo.isConfigured(context) && Repo.uid != null) MessageService.enable(context)
    }
}
