package hu.csalad.messenger.service

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.Scheduled
import hu.csalad.messenger.data.ScheduledText
import kotlinx.coroutines.delay
import java.util.UUID
import java.util.concurrent.TimeUnit

/** A megadott időben elküldi az üzenetet; a telefon ezt néhány percet késleltetheti. */
class ScheduledSend(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY) ?: return Result.success()
        val item = Scheduled.items.firstOrNull { it.id == id } ?: return Result.success()
        // Másik fiókba belépve a korábbi üzenete nem megy el
        if (Repo.uid == item.sender) {
            Repo.sendText(item.chatId, item.text) { Log.w("ScheduledSend", it) }
            delay(5_000)
        }
        Scheduled.remove(applicationContext, id)
        return Result.success()
    }

    companion object {
        private const val KEY = "id"

        fun plan(context: Context, chatId: String, text: String, at: Long) {
            val me = Repo.uid ?: return
            val item = ScheduledText(UUID.randomUUID().toString(), me, chatId, text, at)
            Scheduled.add(context, item)
            val request = OneTimeWorkRequestBuilder<ScheduledSend>()
                .setInitialDelay((at - System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(workDataOf(KEY to item.id))
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("idozitett_${item.id}", ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context, id: String) {
            WorkManager.getInstance(context).cancelUniqueWork("idozitett_$id")
            Scheduled.remove(context, id)
        }
    }
}
