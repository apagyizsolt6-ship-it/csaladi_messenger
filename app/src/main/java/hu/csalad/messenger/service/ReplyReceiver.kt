package hu.csalad.messenger.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import hu.csalad.messenger.data.Repo

/** Az értesítésbe írt választ küldi el, az app megnyitása nélkül. */
class ReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val chatId = intent.getStringExtra(Notifier.EXTRA_CHAT) ?: return
        val text = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(Notifier.KEY_REPLY)?.toString()?.trim().orEmpty()
        if (text.isEmpty() || !Repo.isConfigured(context) || Repo.uid == null) return

        Repo.sendText(chatId, text.take(4000)) {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
        }
        Repo.markRead(chatId)
        NotificationManagerCompat.from(context).cancel(chatId, 0)
    }
}
