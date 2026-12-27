package hu.csalad.messenger.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.csalad.messenger.data.Chat
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Repo

/** Az olvasatlanok száma; amíg nem ismert, „Új”. Csak olvasatlan csevegésnél hívandó. */
@Composable
fun unreadLabel(chat: Chat, me: String): String {
    val since = chat.readAt[me] ?: 0L
    val flow = remember(chat.id, since) { Repo.newMessagesFlow(chat.id, since) }
    val messages by flow.collectAsStateWithLifecycle(emptyList())
    val count = messages.count { it.sender != me && it.kind != Kind.DELETED }
    return when {
        messages.size >= 100 -> "99+"
        count == 0 -> "Új"
        else -> count.toString()
    }
}
