package hu.csalad.messenger.service

import android.content.Context
import android.os.Build
import android.util.Log
import hu.csalad.messenger.data.Chat
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Options
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.ui.store
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A bekapcsolás óta kapott képek maguktól a Galériába kerülnek. */
object AutoSave {
    private const val PREFS = "automentes"
    private val lock = Mutex()

    suspend fun handle(context: Context, me: String, chats: List<Chat>) {
        if (Build.VERSION.SDK_INT < 29 || !Options.autoSave) return
        lock.withLock {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            for (chat in chats) {
                val since = maxOf(Options.autoSaveSince, prefs.getLong(chat.id, 0))
                if (chat.lastAt <= since) continue
                try {
                    val images = Repo.recentMessages(chat.id, 30).filter {
                        it.kind == Kind.IMAGE && !it.isSticker && it.sender != me && it.createdAt > since
                    }
                    for (image in images.sortedBy { it.createdAt }) {
                        val file = Repo.loadMedia(context, chat.id, image.id, image.parts)
                        withContext(Dispatchers.IO) { store(context, file, image) }
                        prefs.edit().putLong(chat.id, image.createdAt).apply()
                    }
                    prefs.edit().putLong(chat.id, chat.lastAt).apply()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("AutoSave", "Most nem sikerült, a következő üzenetnél újra", e)
                }
            }
        }
    }
}
