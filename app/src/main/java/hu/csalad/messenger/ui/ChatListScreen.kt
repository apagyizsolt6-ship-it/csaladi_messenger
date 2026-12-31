package hu.csalad.messenger.ui

import hu.csalad.messenger.data.CLEARED_TEXT
import hu.csalad.messenger.data.HomeStyle
import hu.csalad.messenger.data.savedChatId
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import hu.csalad.messenger.data.Options
import java.time.LocalTime
import hu.csalad.messenger.data.Look
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.border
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

internal data class ChatItem(
    val chatId: String,
    val title: String,
    val color: Color?,
    val chat: Chat,
    val photo: ByteArray? = null,
    val isOnline: Boolean = false
)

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

    var muting by remember { mutableStateOf<ChatItem?>(null) }
    muting?.let { row ->
        // Családtagnál menü jön (átnevezés is), a közös csevegéseknél csak a némítás
        val person = members.firstOrNull { it.uid != me && directChatId(me, it.uid) == row.chatId }
        if (person != null) PersonMenu(person, row.chatId) { muting = null }
        else MuteDialog(row.chatId, row.title) { muting = null }
    }

    val family = rows.first()
    val myName = names[me].orEmpty()
    if (Options.homeStyle != HomeStyle.CLASSIC) {
        StyledHome(
            me = me,
            members = members,
            family = family,
            direct = direct,
            presence = direct.associate { row ->
                row.chatId to members.firstOrNull { directChatId(me, it.uid) == row.chatId }
                    ?.let { presenceLabel(presence[it.uid], now) }
            },
            onOpen = onOpen,
            onSettings = onSettings,
            onMute = { muting = it }
        )
        return
    }
    Scaffold(
        modifier = Modifier.background(screenBrush()),
        containerColor = Color.Transparent
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { ListHeader(myName, onSettings) }
            if (direct.isNotEmpty()) item { PeopleRow(direct, onOpen) }
            item { BackgroundHint() }
            item {
                FamilyCard(family, me, names, { muting = family }) { onOpen(family.chatId) }
            }
            items(direct, key = { it.chatId }) { row ->
                ChatRow(row, me, names, { muting = row }) { onOpen(row.chatId) }
            }
            item {
                val id = savedChatId(me)
                val saved = ChatItem(id, "Mentett üzenetek", null, byId[id] ?: Chat(id))
                ChatRow(saved, me, names, { muting = saved }) { onOpen(id) }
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

internal fun greeting(hour: Int): String = when (hour) {
    in 5..9 -> "Jó reggelt"
    in 10..17 -> "Szép napot"
    else -> "Jó estét"
}

@Composable
private fun ListHeader(myName: String, onSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "CSALÁD",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                greeting(LocalTime.now().hour) + if (myName.isBlank()) "!" else ", $myName",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = if (Look.premium) FontFamily.Serif else null,
                maxLines = 2
            )
        }
        SosButton()
        IconButton(onClick = onSettings) {
            Icon(Icons.Outlined.Settings, contentDescription = "Beállítások")
        }
    }
}

/** A családtagok körben; koppintásra a kettes csevegés nyílik meg. */
@Composable
private fun PeopleRow(people: List<ChatItem>, onOpen: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(people.sortedBy { it.title.lowercase() }, key = { it.chatId }) { person ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.width(64.dp).clickable { onOpen(person.chatId) }
            ) {
                OnlineAvatar(person, 60)
                Text(
                    person.title,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun OnlineAvatar(row: ChatItem, size: Int) {
    Box(contentAlignment = Alignment.BottomEnd) {
        Avatar(row.title, row.color ?: fillColor(), size.dp, row.photo)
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
}

/** A közös családi csevegés kiemelt kártyája. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FamilyCard(
    row: ChatItem,
    me: String,
    names: Map<String, String>,
    onLongClick: () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(fillBrush())
            .combinedClickable(onLongClickLabel = "Lehetőségek", onLongClick = onLongClick, onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (Options.isMuted(row.chatId)) "Családi kör 🔕" else "Családi kör",
                color = onFill(),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = if (Look.premium) FontFamily.Serif else null
            )
            Text(
                previewLine(row, me, names),
                color = onFill(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (row.chat.isUnreadFor(me)) {
            Text(
                unreadLabel(row.chat, me),
                color = fillColor(),
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(onFill())
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

internal fun previewLine(row: ChatItem, me: String, names: Map<String, String>): String {
    val chat = row.chat
    return when {
        chat.lastAt == 0L -> "Még nincs üzenet"
        chat.lastText == CLEARED_TEXT -> CLEARED_TEXT
        chat.lastSender == me -> "Te: ${chat.lastText}"
        row.chatId == FAMILY_CHAT -> "${names[chat.lastSender] ?: "Volt tag"}: ${chat.lastText}"
        else -> chat.lastText
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(
    row: ChatItem,
    me: String,
    names: Map<String, String>,
    onLongClick: () -> Unit,
    onClick: () -> Unit
) {
    val chat = row.chat
    val isUnread = chat.isUnreadFor(me)
    val preview = previewLine(row, me, names)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
            .combinedClickable(onLongClickLabel = "Lehetőségek", onLongClick = onLongClick, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        OnlineAvatar(row, 50)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (Options.isMuted(row.chatId)) "${row.title} 🔕" else row.title,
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
                Text(
                    unreadLabel(chat, me),
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

/** Addig látszik, amíg az értesítésekhez hiányzik valamelyik engedély. */
@Composable
internal fun BackgroundHint() {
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
