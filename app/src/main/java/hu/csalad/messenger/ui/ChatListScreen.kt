package hu.csalad.messenger.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.csalad.messenger.data.Chat
import hu.csalad.messenger.data.FAMILY_CHAT
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.directChatId
import hu.csalad.messenger.data.listTimeLabel
import hu.csalad.messenger.data.presenceLabel
import hu.csalad.messenger.service.Notifier
import kotlinx.coroutines.delay

private data class ChatItem(
    val chatId: String,
    val title: String,
    val color: Color?,
    val chat: Chat,
    val photo: ByteArray? = null,
    val isOnline: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(
    me: String,
    members: List<Member>,
    onOpen: (String) -> Unit,
    onSettings: () -> Unit
) {
    val chatsFlow = remember(me) { Repo.chatsFlow(me) }
    val chats by chatsFlow.collectAsStateWithLifecycle(emptyList())
    val names = members.associate { it.uid to it.name }
    val byId = chats.associateBy { it.id }

    val presenceFlow = remember { Repo.allPresenceFlow() }
    val presence by presenceFlow.collectAsStateWithLifecycle(emptyMap())
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(presence) {
        while (true) {
            now = System.currentTimeMillis()
            delay(10_000)
        }
    }

    // Akivel még nem beszéltél, ő is ott van a listában
    val direct = members.filter { it.uid != me }.map { member ->
        val id = directChatId(me, member.uid)
        ChatItem(id, member.name, memberColor(member.uid), byId[id] ?: Chat(id), member.photo,
            presenceLabel(presence[member.uid], now) == "Online")
    }.sortedByDescending { it.chat.lastAt }
    val rows = listOf(ChatItem(FAMILY_CHAT, "Család", null, byId[FAMILY_CHAT] ?: Chat(FAMILY_CHAT))) + direct

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Családi Messenger", fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Beállítások")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item { BackgroundHint() }
            items(rows, key = { it.chatId }) { row ->
                ChatRow(row, me, names) { onOpen(row.chatId) }
            }
            if (direct.isEmpty()) {
                item {
                    Text(
                        "Még csak te vagy itt. A Beállításokban találod a meghívókódot, " +
                            "azt küldd el a családnak.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatRow(row: ChatItem, me: String, names: Map<String, String>, onClick: () -> Unit) {
    val chat = row.chat
    val isUnread = chat.isUnreadFor(me)
    val preview = when {
        chat.lastAt == 0L -> "Még nincs üzenet"
        chat.lastSender == me -> "Te: ${chat.lastText}"
        row.chatId == FAMILY_CHAT -> "${names[chat.lastSender] ?: "Volt tag"}: ${chat.lastText}"
        else -> chat.lastText
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Avatar(row.title, row.color ?: MaterialTheme.colorScheme.primary, photo = row.photo)
            if (row.isOnline) {
                Box(
                    Modifier
                        .size(15.dp)
                        .background(MaterialTheme.colorScheme.background, CircleShape)
                        .padding(2.dp)
                        .background(Color(0xFF2EBD59), CircleShape)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                row.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                preview,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (isUnread) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isUnread) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (chat.lastAt > 0) {
                Text(
                    listTimeLabel(chat.lastAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isUnread) {
                Box(
                    Modifier.size(11.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
            }
        }
    }
}

/** Addig látszik, amíg az értesítésekhez hiányzik valamelyik engedély. */
@Composable
private fun BackgroundHint() {
    val context = LocalContext.current
    var canNotify by remember { mutableStateOf(Notifier.canNotify(context)) }
    var isExempt by remember { mutableStateOf(isBatteryExempt(context)) }
    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { canNotify = it }

    LaunchedEffect(Unit) {
        if (!canNotify && Build.VERSION.SDK_INT >= 33) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LifecycleResumeEffect(Unit) {
        canNotify = Notifier.canNotify(context)
        isExempt = isBatteryExempt(context)
        onPauseOrDispose { }
    }
    if (canNotify && isExempt) return

    Card(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                if (!canNotify) "Az értesítések ki vannak kapcsolva, így nem veszed észre az új üzenetet."
                else "Engedélyezd a háttérben futást, különben az értesítés késhet."
            )
            TextButton(onClick = {
                if (!canNotify) openNotificationSettings(context) else requestExemption(context)
            }) {
                Text("Bekapcsolom")
            }
        }
    }
}

private fun isBatteryExempt(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)
        .isIgnoringBatteryOptimizations(context.packageName)

// Nem Play Áruházas app, és az azonnali értesítéshez tényleg kell
@SuppressLint("BatteryLife")
private fun requestExemption(context: Context) {
    val direct = Intent(
        AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}")
    )
    runCatching { context.startActivity(direct) }.onFailure {
        runCatching {
            context.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}

private fun openNotificationSettings(context: Context) {
    context.startActivity(
        Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
    )
}
