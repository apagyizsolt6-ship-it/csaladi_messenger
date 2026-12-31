package hu.csalad.messenger.ui

import androidx.compose.foundation.layout.width
import hu.csalad.messenger.call.GroupCalls
import hu.csalad.messenger.data.parseCallRecord
import hu.csalad.messenger.data.Kind
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.csalad.messenger.call.Calls
import hu.csalad.messenger.data.HomeStyle
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.Options
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.directChatId
import hu.csalad.messenger.data.listTimeLabel
import hu.csalad.messenger.data.savedChatId
import hu.csalad.messenger.data.searchMessages
import kotlinx.coroutines.CancellationException
import java.time.LocalTime

private const val CHATS = 0
private const val CALLS = 1

/** Az A (színátmenetes) és a B (csempés) kezdőképernyő, alsó menüvel. */
@Composable
internal fun StyledHome(
    me: String,
    members: List<Member>,
    family: ChatItem,
    direct: List<ChatItem>,
    presence: Map<String, String?>,
    onOpen: (String) -> Unit,
    onSettings: () -> Unit,
    onMute: (ChatItem) -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(CHATS) }
    BackHandler(enabled = tab != CHATS) { tab = CHATS }
    val names = members.associate { it.uid to it.name }
    val gradient = Options.homeStyle == HomeStyle.GRADIENT
    Scaffold(
        modifier = Modifier.background(screenBrush()),
        containerColor = Color.Transparent,
        bottomBar = { BottomMenu(tab, { tab = it }, onSettings) }
    ) { padding ->
        val inside = Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())
        when {
            tab == CALLS -> CallList(me, members, inside)
            gradient -> GradientHome(me, names, family, direct, onOpen, onMute, inside)
            else -> TileHome(me, members, names, family, direct, presence, onOpen, onMute, inside)
        }
    }
}

@Composable
private fun BottomMenu(tab: Int, onTab: (Int) -> Unit, onSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(6.dp)
    ) {
        @Composable
        fun item(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
            val color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable(onClick = onClick)
                    .padding(vertical = 7.dp)
            ) {
                Icon(icon, contentDescription = null, tint = color)
                Text(label, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        item("Hívások", Icons.Outlined.Call, tab == CALLS) { onTab(CALLS) }
        item("Csevegés", Icons.AutoMirrored.Outlined.Chat, tab == CHATS) { onTab(CHATS) }
        item("Beállítás", Icons.Outlined.Settings, false, onSettings)
    }
}

@Composable
private fun CallList(me: String, members: List<Member>, modifier: Modifier) {
    val context = LocalContext.current
    val others = members.filter { it.uid != me }
    var history by remember { mutableStateOf<List<Pair<String, Message>>?>(null) }
    LaunchedEffect(others.map { it.uid }) {
        val all = mutableListOf<Pair<String, Message>>()
        for (member in others) {
            try {
                Repo.recentMessages(directChatId(me, member.uid), 200)
                    .filter { it.kind == Kind.TEXT && parseCallRecord(it.text) != null }
                    .forEach { all.add(member.uid to it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Még nem beszéltek: nincs előzmény
            }
        }
        history = all.sortedByDescending { it.second.createdAt }.take(50)
    }
    LazyColumn(
        modifier = modifier.statusBarsPadding(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("Hívások", fontSize = 28.sp, fontWeight = FontWeight.Bold) }
        items(others, key = { it.uid }) { member ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Avatar(member.name, memberColor(member.uid), 50.dp, member.photo)
                Text(member.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                CallButtons(member)
            }
        }
        item { Text("Előzmények", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        val entries = history
        if (entries == null) item { Text("Betöltés…") }
        else if (entries.isEmpty()) item { Text("Még nincs hívás.") }
        else items(entries, key = { it.first + it.second.id }) { (uid, message) ->
            val member = others.firstOrNull { it.uid == uid }
            val info = parseCallRecord(message.text)
            if (member != null && info != null) {
                val outgoing = message.sender == me
                val what = when {
                    info.duration != null -> "${if (outgoing) "Kimenő" else "Bejövő"} · ${info.duration}"
                    outgoing -> "Kimenő · nem vette fel"
                    else -> "Nem fogadott"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable(onClickLabel = "Visszahívás") {
                            context.startActivity(Calls.intent(context, member.uid, member.name, info.isVideo))
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(if (info.isVideo) Icons.Outlined.Videocam else Icons.Outlined.Call, contentDescription = null)
                    Column(Modifier.weight(1f)) {
                        Text(member.name, fontWeight = FontWeight.Bold)
                        Text(
                            what,
                            fontSize = 13.sp,
                            color = if (info.duration == null && !outgoing) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(listTimeLabel(message.createdAt), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun CallButtons(member: Member) {
    val context = LocalContext.current
    Circle(Icons.Outlined.Call, "Hívás: ${member.name}") {
        context.startActivity(Calls.intent(context, member.uid, member.name, false))
    }
    Circle(Icons.Outlined.Videocam, "Videóhívás: ${member.name}") {
        context.startActivity(Calls.intent(context, member.uid, member.name, true))
    }
}

@Composable
private fun Circle(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface) }
}

@Composable
private fun NewBadge(label: String, background: Color, content: Color) {
    Text(
        label,
        color = content,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        modifier = Modifier.clip(CircleShape).background(background).padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

private fun title(myName: String): String =
    greeting(LocalTime.now().hour) + if (myName.isBlank()) "!" else ", $myName"

// ---- A: színátmenetes fejléc ----

@Composable
private fun GradientHome(
    me: String,
    names: Map<String, String>,
    family: ChatItem,
    direct: List<ChatItem>,
    onOpen: (String) -> Unit,
    onMute: (ChatItem) -> Unit,
    modifier: Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }
    var loaded by remember { mutableStateOf<List<Pair<ChatItem, Message>>?>(null) }
    val searching = query.trim().length >= 2
    val saved = ChatItem(savedChatId(me), "Mentett üzenetek", null, family.chat)
    // Egyszer tölti le a legutóbbi üzeneteket, hogy ne fogyjon feleslegesen a keret
    LaunchedEffect(searching) {
        if (!searching || loaded != null) return@LaunchedEffect
        val all = mutableListOf<Pair<ChatItem, Message>>()
        for (chat in listOf(family) + direct + saved) {
            try {
                Repo.recentMessages(chat.chatId, 200).forEach { all.add(chat to it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Még nem létező csevegés: nincs mit keresni benne
            }
        }
        loaded = all.sortedByDescending { it.second.createdAt }
    }
    val found = loaded?.let { all ->
        val hits = searchMessages(all.map { it.second }, query).toSet()
        all.filter { it.second in hits }
    }

    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 8.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
                    .background(fillBrush())
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 44.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("CSALÁD", color = onFill(), letterSpacing = 3.sp, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(title(names[me].orEmpty()), color = onFill(), fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                    }
                    SosButton()
                }
                Spacer(Modifier.height(16.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(direct.sortedBy { it.title.lowercase() }, key = { it.chatId }) { person ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { onOpen(person.chatId) }
                        ) {
                            Box(Modifier.border(3.dp, Color(0xFFFFB38A), CircleShape).padding(5.dp)) {
                                OnlineAvatar(person, 56)
                            }
                            Text(person.title, color = onFill(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(60) },
                placeholder = { Text("Keresés az üzenetekben") },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier.offset(y = (-38).dp).padding(horizontal = 14.dp).fillMaxWidth()
            )
        }
        if (searching) {
            if (found == null) item { Text("Keresés…", Modifier.padding(horizontal = 20.dp)) }
            else if (found.isEmpty()) item { Text("Nincs találat.", Modifier.padding(horizontal = 20.dp)) }
            else items(found.take(50), key = { it.first.chatId + it.second.id }) { (chat, message) ->
                Column(
                    modifier = Modifier
                        .padding(horizontal = 14.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { onOpen(chat.chatId) }
                        .padding(14.dp)
                ) {
                    Text(
                        "${chat.title} · ${listTimeLabel(message.createdAt)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(message.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            item { BackgroundHint() }
            items(direct, key = { it.chatId }) { row ->
                GradientRow(row, me, names, { onMute(row) }) { onOpen(row.chatId) }
            }
            item { GradientRow(family, me, names, { onMute(family) }) { onOpen(family.chatId) } }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GradientRow(
    row: ChatItem,
    me: String,
    names: Map<String, String>,
    onLongClick: () -> Unit,
    onClick: () -> Unit
) {
    val isFamily = row.chatId == hu.csalad.messenger.data.FAMILY_CHAT
    val name = if (isFamily) "Családi kör" else row.title
    Row(
        modifier = Modifier
            .padding(horizontal = 14.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                if (isFamily) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainer
            )
            .combinedClickable(onLongClickLabel = "Lehetőségek", onLongClick = onLongClick, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (isFamily) Text("👪", fontSize = 34.sp) else OnlineAvatar(row, 54)
        Column(Modifier.weight(1f)) {
            Text(
                if (Options.isMuted(row.chatId)) "$name 🔕" else name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                previewLine(row, me, names),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (row.chat.lastAt > 0) {
                Text(listTimeLabel(row.chat.lastAt), style = MaterialTheme.typography.labelMedium)
            }
            if (row.chat.isUnreadFor(me)) NewBadge(unreadLabel(row.chat, me), fillColor(), onFill())
        }
    }
}

// ---- B: nagy csempék ----

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun TileHome(
    me: String,
    members: List<Member>,
    names: Map<String, String>,
    family: ChatItem,
    direct: List<ChatItem>,
    presence: Map<String, String?>,
    onOpen: (String) -> Unit,
    onMute: (ChatItem) -> Unit,
    modifier: Modifier
) {
    LazyColumn(
        modifier = modifier.statusBarsPadding(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title(names[me].orEmpty()) + " 👋", fontSize = 28.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                SosButton()
            }
        }
        item { BackgroundHint() }
        items(direct.chunked(2)) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { row ->
                    val member = members.firstOrNull { directChatId(me, it.uid) == row.chatId }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(30.dp))
                            .background((row.color ?: fillColor()).copy(alpha = 0.18f))
                            .combinedClickable(
                                onLongClickLabel = "Lehetőségek",
                                onLongClick = { onMute(row) },
                                onClick = { onOpen(row.chatId) }
                            )
                            .padding(vertical = 16.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OnlineAvatar(row, 84)
                        Text(
                            if (Options.isMuted(row.chatId)) "${row.title} 🔕" else row.title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            presence[row.chatId] ?: " ",
                            fontSize = 12.sp,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                        if (row.chat.isUnreadFor(me)) NewBadge(unreadLabel(row.chat, me), fillColor(), onFill())
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Circle(Icons.AutoMirrored.Outlined.Chat, "Üzenet: ${row.title}") { onOpen(row.chatId) }
                            if (member != null) CallButtons(member)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(30.dp))
                    .background(fillBrush())
                    .combinedClickable(
                        onLongClickLabel = "Lehetőségek",
                        onLongClick = { onMute(family) },
                        onClick = { onOpen(family.chatId) }
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (Options.isMuted(family.chatId)) "Családi kör 🔕" else "Családi kör",
                        color = onFill(),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (family.chat.isUnreadFor(me)) NewBadge(unreadLabel(family.chat, me), onFill(), fillColor())
                    val context = LocalContext.current
                    Circle(Icons.Outlined.Call, "Családi hívás") {
                        context.startActivity(GroupCalls.intent(context, false))
                    }
                    Spacer(Modifier.width(6.dp))
                    Circle(Icons.Outlined.Videocam, "Családi videóhívás") {
                        context.startActivity(GroupCalls.intent(context, true))
                    }
                }
                Text(
                    previewLine(family, me, names),
                    color = onFill(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                        .padding(12.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                    members.forEach { Avatar(it.name, memberColor(it.uid), 36.dp, it.photo) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeStylePicker() {
    val context = LocalContext.current
    Text("A kezdőképernyő stílusa", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HomeStyle.entries.forEach {
            FilterChip(
                selected = Options.homeStyle == it,
                onClick = { Options.setHomeStyle(context, it) },
                label = { Text(it.label) },
                shape = CircleShape
            )
        }
    }
}
