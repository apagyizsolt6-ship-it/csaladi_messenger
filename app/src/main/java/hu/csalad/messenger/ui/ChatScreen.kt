package hu.csalad.messenger.ui

import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import android.view.WindowManager
import android.content.ContextWrapper
import android.app.Activity
import kotlinx.coroutines.awaitCancellation
import hu.csalad.messenger.data.Typed
import hu.csalad.messenger.data.KeyboardStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import android.speech.RecognizerIntent
import hu.csalad.messenger.call.GroupCalls
import hu.csalad.messenger.data.NUDGE_TEXT
import hu.csalad.messenger.service.OnlineWatch
import androidx.compose.material.icons.outlined.PushPin
import hu.csalad.messenger.data.REQUEST_WINDOW_MS
import hu.csalad.messenger.data.Request
import hu.csalad.messenger.data.Answer
import hu.csalad.messenger.data.ASK_WHERE
import hu.csalad.messenger.service.LiveLocationService
import hu.csalad.messenger.data.STICKER
import hu.csalad.messenger.call.Phase
import hu.csalad.messenger.call.CallActivity
import hu.csalad.messenger.service.ScheduledSend
import hu.csalad.messenger.data.listTimeLabel
import hu.csalad.messenger.data.seenBy
import hu.csalad.messenger.data.savedChatId
import hu.csalad.messenger.data.albums
import androidx.compose.material.icons.outlined.PhotoCamera
import android.provider.ContactsContract
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import hu.csalad.messenger.data.directChatId
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.outlined.Close
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.csalad.messenger.call.Calls
import hu.csalad.messenger.data.Chat
import hu.csalad.messenger.data.CurrentLocation
import hu.csalad.messenger.data.FAMILY_CHAT
import hu.csalad.messenger.data.Images
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Look
import hu.csalad.messenger.data.Options
import hu.csalad.messenger.data.Wallpaper
import hu.csalad.messenger.data.presenceLabel
import hu.csalad.messenger.data.previewText
import hu.csalad.messenger.data.searchMessages
import hu.csalad.messenger.data.timeLabel
import hu.csalad.messenger.data.MAX_VOICE_MS
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.VoicePlayer
import hu.csalad.messenger.data.VoiceRecorder
import hu.csalad.messenger.data.dateOf
import hu.csalad.messenger.data.dayLabel
import hu.csalad.messenger.data.durationLabel
import hu.csalad.messenger.data.otherMember
import hu.csalad.messenger.data.endsRun
import hu.csalad.messenger.data.needsTimeHeader
import hu.csalad.messenger.data.readHeads
import java.time.LocalDate
import androidx.compose.ui.text.font.FontWeight
import hu.csalad.messenger.service.Notifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.io.File

private const val PAGE = 50
private const val SEARCH_LIMIT = 1000

@Composable
fun ChatScreen(me: String, chatId: String, members: List<Member>, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val names = members.associate { it.uid to it.name }
    val other = otherMember(chatId, me)
    val isSaved = chatId == savedChatId(me)
    val title = when {
        isSaved -> "Mentett üzenetek"
        other == null -> "Család"
        else -> names[other] ?: "Volt tag"
    }

    val chatFlow = remember(chatId) { Repo.chatFlow(chatId) }
    val chat by chatFlow.collectAsStateWithLifecycle(Chat(chatId))
    var limit by remember(chatId) { mutableIntStateOf(PAGE) }
    val messagesFlow = remember(chatId, limit) { Repo.messagesFlow(chatId, limit) }
    var messages by remember(chatId) { mutableStateOf<List<Message>>(emptyList()) }
    val latest by messagesFlow.collectAsStateWithLifecycle(null)
    // Lapozás közben a régi lista látszik, amíg a bővebb megérkezik
    LaunchedEffect(latest) { latest?.let { messages = it } }

    val listState = rememberLazyListState()
    val player = remember { VoicePlayer() }
    DisposableEffect(Unit) { onDispose { player.stop() } }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(2_000)
        }
    }
    val presenceFlow = remember(other) { if (other == null) flowOf(null) else Repo.presenceFlow(other) }
    val presence by presenceFlow.collectAsStateWithLifecycle(null)

    // Addig látszik valaki gépelőnek, amíg friss a jelzése; az órák eltérése nem számít
    val typingFlow = remember(chatId) { Repo.typingFlow(chatId) }
    val typingMarks by typingFlow.collectAsStateWithLifecycle(emptyMap())
    val typingUntil = remember(chatId) { mutableStateMapOf<String, Pair<Long, Long>>() }
    LaunchedEffect(typingMarks) {
        val time = System.currentTimeMillis()
        typingUntil.keys.retainAll(typingMarks.keys)
        typingMarks.forEach { (uid, at) ->
            if (typingUntil[uid]?.first != at && time - at < 60_000) {
                typingUntil[uid] = at to time + 7_000
            }
        }
        now = time
    }
    val typing = typingUntil.filter { it.key != me && it.value.second > now }.keys
        .mapNotNull { names[it] }
    val status = when {
        isSaved -> "Csak te látod"
        typing.isNotEmpty() && other != null -> "éppen ír…"
        typing.isNotEmpty() -> "${typing.joinToString()} éppen ír…"
        other != null -> presenceLabel(presence, now)
        else -> members.joinToString { if (it.uid == me) "te" else it.name }
    }

    val pinsFlow = remember(chatId) { Repo.pinsFlow(chatId) }
    val pins by pinsFlow.collectAsStateWithLifecycle(emptyList())
    var showPins by remember { mutableStateOf(false) }
    var query by remember(chatId) { mutableStateOf<String?>(null) }
    var pool by remember(chatId) { mutableStateOf<List<Message>?>(null) }
    var jumpTo by remember(chatId) { mutableStateOf<String?>(null) }
    var highlighted by remember(chatId) { mutableStateOf<String?>(null) }
    var replying by remember(chatId) { mutableStateOf<Message?>(null) }
    var editing by remember(chatId) { mutableStateOf<Message?>(null) }
    // Névre szóló üzenet: csak a közös csevegésben
    val noTag = Request(emptyList(), remind = 10)
    var tag by remember(chatId) { mutableStateOf(noTag) }
    var isTagging by remember(chatId) { mutableStateOf(false) }
    var whereFor by remember(chatId) { mutableStateOf<String?>(null) }
    val quotes = remember(chatId) { mutableStateMapOf<String, Message>() }
    BackHandler(enabled = query != null) { query = null }
    LaunchedEffect(query != null) {
        if (query != null) {
            try {
                pool = Repo.recentMessages(chatId, SEARCH_LIMIT)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                pool = messages
            }
        }
    }
    // Keresésből vagy idézetből ugrás: ha kell, előbb több üzenetet tölt be
    LaunchedEffect(jumpTo, messages) {
        val target = jumpTo ?: return@LaunchedEffect
        val index = messages.indexOfFirst { it.id == target }
        if (index >= 0) {
            listState.scrollToItem(index)
            highlighted = target
            jumpTo = null
        } else if (messages.size >= limit && limit < SEARCH_LIMIT) {
            limit += 200
        } else if (messages.size < limit && latest != null) {
            jumpTo = null
        } else if (messages.size >= limit) {
            jumpTo = null
            Toast.makeText(context, "Ez az üzenet túl régi, idáig nem lehet visszaugrani.", Toast.LENGTH_LONG).show()
        }
    }
    LaunchedEffect(highlighted) {
        if (highlighted != null) {
            delay(2_500)
            highlighted = null
        }
    }

    var isResumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(chatId) {
        isResumed = true
        Notifier.visibleChat = chatId
        onPauseOrDispose {
            isResumed = false
            Notifier.visibleChat = null
        }
    }
    LaunchedEffect(chat.lastAt, chat.lastSender, isResumed) {
        if (isResumed && chat.isUnreadFor(me)) Repo.markRead(chatId)
    }

    // Új üzenetnél csak akkor ugrik le, ha eleve lent vagy, vagy te küldted
    val newestId = messages.firstOrNull()?.id
    LaunchedEffect(newestId) {
        val isMine = messages.firstOrNull()?.sender == me
        if (newestId != null && (isMine || listState.firstVisibleItemIndex <= 2)) {
            listState.animateScrollToItem(0)
        }
    }
    val reachedTop by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 3
        }
    }
    LaunchedEffect(reachedTop, messages.size) {
        if (reachedTop && messages.size >= limit) limit += PAGE
    }

    var selected by remember { mutableStateOf<Message?>(null) }
    var showColors by remember { mutableStateOf(false) }
    var forwarding by remember { mutableStateOf<List<Message>>(emptyList()) }
    // Több üzenet kijelölése
    var picked by remember(chatId) { mutableStateOf<Set<String>>(emptySet()) }
    var isDeletingPicked by remember(chatId) { mutableStateOf(false) }
    var isPickingDate by remember(chatId) { mutableStateOf(false) }
    var nudgedAt by remember(chatId) { mutableStateOf(0L) }
    var showImages by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var openImage by remember { mutableStateOf<Message?>(null) }
    var editedImage by rememberSaveable(chatId) { mutableStateOf<String?>(null) }
    // Több kép vagy videó küldése előtt lehet hozzá írni
    var pendingMedia by remember(chatId) { mutableStateOf<List<Uri>>(emptyList()) }
    if (pendingMedia.isNotEmpty()) {
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingMedia = emptyList() },
            title = { Text("${pendingMedia.size} elem küldése") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(4000) },
                    placeholder = { Text("Írj hozzá (nem kötelező)") },
                    maxLines = 4
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Uploads.sendAll(context, chatId, pendingMedia, note)
                    pendingMedia = emptyList()
                }) { Text("Küldés") }
            },
            dismissButton = { TextButton(onClick = { pendingMedia = emptyList() }) { Text("Mégse") } }
        )
    }
    var isBusy by remember { mutableStateOf(false) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    fun launchTask(block: suspend () -> Unit) {
        scope.launch {
            isBusy = true
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(Repo.describe(e))
            } finally {
                isBusy = false
            }
        }
    }

    // „Hol vagy?” válasz: a helyzet elküldése és a kérés lezárása
    val whereLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val asked = whereFor ?: return@rememberLauncherForActivityResult
        whereFor = null
        if (granted.values.none { it }) {
            toast("A hely küldéséhez engedélyezd a helymeghatározást.")
        } else {
            launchTask {
                val location = CurrentLocation.get(context)
                if (location == null) {
                    toast("Nem sikerült. Be van kapcsolva a helymeghatározás?")
                } else {
                    Repo.sendLocation(chatId, location.latitude, location.longitude, ::toast)
                    Repo.answer(asked, Answer.DONE)
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.background(screenBrush()),
        containerColor = Color.Transparent,
        topBar = {
            ChatHeader(
                title = title,
                status = status,
                isTyping = typing.isNotEmpty(),
                partner = members.firstOrNull { it.uid == other },
                isOnline = status == "Online",
                search = query,
                onSearch = { query = it },
                onBack = { if (query != null) query = null else onBack() },
                onCall = when {
                    other != null -> { isVideo: Boolean ->
                        context.startActivity(Calls.intent(context, other, title, isVideo))
                    }
                    chatId == FAMILY_CHAT -> { isVideo: Boolean ->
                        context.startActivity(GroupCalls.intent(context, isVideo))
                    }
                    else -> null
                },
                onColors = { showColors = true },
                onProfile = { showProfile = true }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
        ) {
            // A kitűzött üzenetek adatai; ami nincs betöltve, azt külön lekéri
            val pinned = pins.mapNotNull { id ->
                val message = messages.firstOrNull { it.id == id } ?: quotes[id]
                if (message == null) {
                    LaunchedEffect(id) {
                        try {
                            Repo.fetchMessage(chatId, id)?.let { quotes[id] = it }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            // Most nem érhető el, a következő megnyitáskor újra
                        }
                    }
                }
                message?.takeIf { it.kind != Kind.DELETED }
            }
            if (query == null) {
                ChatChips(
                    pinned = pinned.firstOrNull()?.let { previewText(it.kind, it.text) },
                    morePinned = (pinned.size - 1).coerceAtLeast(0),
                    onPinned = {
                        if (pinned.size == 1) jumpTo = pinned.first().id else showPins = true
                    },
                    onImages = { showImages = true },
                    onSearch = { pool = null; query = "" },
                    onDate = { isPickingDate = true },
                    onNudge = if (other == null) null else ({
                        if (System.currentTimeMillis() - nudgedAt > 10_000) {
                            nudgedAt = System.currentTimeMillis()
                            Repo.sendText(chatId, NUDGE_TEXT, null, ::toast)
                            toast("Megbökted 👋")
                        } else {
                            toast("Várj egy kicsit a következő bökéssel.")
                        }
                    })
                )
            }
            val urgent = messages.firstOrNull {
                val request = it.request
                chatId == FAMILY_CHAT && request != null && request.urgent && it.sender != me &&
                    it.kind != Kind.DELETED && me in request.to && me !in request.answers &&
                    now - it.createdAt < REQUEST_WINDOW_MS
            }
            if (urgent != null && query == null) {
                UrgentBanner(
                    urgent,
                    names[urgent.sender] ?: "Volt tag",
                    onOpen = { jumpTo = urgent.id },
                    onSeen = { Repo.answer(urgent.id, Answer.SEEN) }
                )
            }
            if (showPins) {
                AlertDialog(
                    onDismissRequest = { showPins = false },
                    title = { Text("Kitűzött üzenetek") },
                    confirmButton = { TextButton(onClick = { showPins = false }) { Text("Bezárás") } },
                    text = {
                        LazyColumn {
                            items(pinned, key = { it.id }) { message ->
                                Text(
                                    "${authorName(message.sender, me, names)}: " +
                                        previewText(message.kind, message.text),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showPins = false
                                            jumpTo = message.id
                                        }
                                        .padding(vertical = 10.dp)
                                )
                            }
                        }
                    }
                )
            }
            // Kinek a feje melyik üzenet alatt látszik
            val heads = readHeads(messages, chat.readAt, me)
            val groups = albums(messages)
            // A csoport többi képe a legújabbnál jelenik meg, a saját helyükön semmi
            val hidden = groups.values.flatMap { group -> group.dropLast(1).map { it.id } }.toSet()
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            ChatBackground(members.firstOrNull { it.uid == other }?.photo)
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                    // A lista fordított: a következő elem az eggyel régebbi üzenet
                    if (message.id in hidden) return@itemsIndexed
                    val album = groups[message.id]
                    val older = messages.getOrNull(index + (album?.size ?: 1))
                    val firstAt = album?.first()?.createdAt ?: message.createdAt
                    val day = dateOf(firstAt)
                    val hasHeader = needsTimeHeader(older?.createdAt, firstAt)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (hasHeader) {
                            val time = timeLabel(firstAt)
                            Text(
                                if (day == LocalDate.now()) time else "${dayLabel(day)}, $time",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(vertical = 8.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                        val replyId = message.replyTo
                        val quoted = replyId?.let { id ->
                            messages.firstOrNull { it.id == id } ?: quotes[id]
                        }
                        if (replyId != null && quoted == null) {
                            LaunchedEffect(replyId) {
                                try {
                                    Repo.fetchMessage(chatId, replyId)?.let { quotes[replyId] = it }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    // Marad a "Korábbi üzenet" felirat
                                }
                            }
                        }
                        val ids = album?.map { it.id } ?: listOf(message.id)
                        Box {
                        MessageBubble(
                            message = message,
                            chatId = chatId,
                            isMine = message.sender == me,
                            senderName = (names[message.sender] ?: "Volt tag").takeIf {
                                chatId == FAMILY_CHAT && message.sender != me &&
                                    (hasHeader || older?.sender != message.sender)
                            },
                            author = members.firstOrNull { it.uid == message.sender },
                            showAvatar = endsRun(message, messages.getOrNull(index - 1)),
                            chatColor = Options.chatColor(chatId),
                            album = album,
                            heardBy = message.heard.filter { it != message.sender }
                                .mapNotNull { names[it] },
                            onAlbumOpen = { openImage = it },
                            onAlbumLongPress = { selected = it },
                            onRemindOnline = other?.let { uid ->
                                {
                                    OnlineWatch.add(context, uid)
                                    toast("Szólok, amint elérhető (24 órán belül).")
                                }
                            },
                            onCallBack = other?.let { uid ->
                                { isVideo: Boolean ->
                                    context.startActivity(Calls.intent(context, uid, title, isVideo))
                                }
                            },
                            readers = (album?.flatMap { heads[it.id].orEmpty() } ?: heads[message.id].orEmpty())
                                .mapNotNull { uid -> members.firstOrNull { it.uid == uid } },
                            player = player,
                            onLongPress = { selected = message },
                            onOpenImage = { openImage = message },
                            quoted = quoted,
                            quotedName = authorName(quoted?.sender, me, names),
                            onQuoteClick = { jumpTo = replyId },
                            isHighlighted = highlighted == message.id,
                            onDoubleTap = {
                                Repo.react(chatId, message.id, "❤️".takeIf { message.reactions[me] != it })
                            },
                            onSwipeReply = {
                                editing = null
                                replying = message
                            },
                            requestView = if (chatId != FAMILY_CHAT) null else RequestView(
                                me, names,
                                onAnswer = { item, state -> Repo.answer(item.id, state) },
                                onWhere = { item ->
                                    whereFor = item.id
                                    whereLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            )
                        )
                        if (picked.isNotEmpty() && message.kind != Kind.DELETED) {
                            val isPicked = message.id in picked
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .background(
                                        if (isPicked) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        picked = if (isPicked) picked - ids.toSet() else picked + ids
                                    }
                            )
                        }
                        }
                    }
                }
            }
            // Visszagörgetve egy gombbal vissza a legújabb üzenethez
            val isScrolledUp by remember { derivedStateOf { listState.firstVisibleItemIndex > 3 } }
            if (isScrolledUp && query == null) {
                Box(Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
                    RoundButton(Icons.Outlined.KeyboardArrowDown, "Ugrás az aljára", isFilled = true) {
                        scope.launch { listState.animateScrollToItem(0) }
                    }
                }
            }
            val search = query
            if (search != null) {
                SearchResults(
                    search, pool, me, names,
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                ) {
                    jumpTo = it
                    query = null
                }
            }
            EffectOverlay(chatId, messages.firstOrNull(), Modifier.matchParentSize())
            }
            if (typing.isNotEmpty()) {
                TypingBubble(if (other != null) null else typing.joinToString())
            }
            if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Uploads.Progress(chatId)
            // Folyó hívásnál innen lehet visszamenni
            val call = remember(now) { Calls.session?.takeIf { it.phase != Phase.FINISHED } }
            if (call != null) {
                Text(
                    "📞 Folyamatban lévő hívás · vissza",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF22A447))
                        .clickable {
                            context.startActivity(
                                Intent(context, CallActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
            ScheduledBanner(chatId)
            UndoSend(chatId, me, messages) { ids ->
                ids.forEach { message ->
                    Repo.deleteMessage(
                        context, chatId, message, isLast = message.id == newestId, onError = ::toast
                    )
                }
            }
            if (picked.isNotEmpty()) {
                val chosen = messages.filter { it.id in picked }.sortedBy { it.createdAt }
                SelectionBar(
                    count = chosen.size,
                    onSave = {
                        saveToPhone(context, chatId, chosen)
                        picked = emptySet()
                    },
                    onForward = {
                        forwarding = chosen
                        picked = emptySet()
                    },
                    onDelete = { isDeletingPicked = true },
                    onClose = { picked = emptySet() }
                )
                BackHandler { picked = emptySet() }
                if (isDeletingPicked) {
                    val own = chosen.filter { it.sender == me }
                    AlertDialog(
                        onDismissRequest = { isDeletingPicked = false },
                        title = { Text("Törlés mindenkinél") },
                        text = {
                            Text(
                                if (own.isEmpty()) "Csak a saját üzeneteidet törölheted."
                                else "${own.size} saját üzenet törlődik mindenkinél. Nem vonható vissza."
                            )
                        },
                        confirmButton = {
                            TextButton(enabled = own.isNotEmpty(), onClick = {
                                own.forEach {
                                    Repo.deleteMessage(
                                        context, chatId, it, isLast = it.id == newestId, onError = ::toast
                                    )
                                }
                                isDeletingPicked = false
                                picked = emptySet()
                            }) { Text("Törlés", color = MaterialTheme.colorScheme.error) }
                        },
                        dismissButton = {
                            TextButton(onClick = { isDeletingPicked = false }) { Text("Mégse") }
                        }
                    )
                }
            }
            val others = members.filter { it.uid != me }
            if (isTagging) {
                BackHandler { isTagging = false }
                TagPanel(
                    tag, others,
                    onChange = { tag = it },
                    onAskWhere = {
                        Repo.sendRequest("Hol vagy?", null, tag.copy(ask = ASK_WHERE), ::toast)
                        tag = noTag
                        isTagging = false
                    },
                    onClear = {
                        tag = noTag
                        isTagging = false
                    },
                    onClose = { isTagging = false }
                )
            } else if (tag.to.isNotEmpty()) {
                Text(
                    "📌 ${tag.to.joinToString { names[it] ?: "?" }}" +
                        (if (tag.urgent) " · 🔥 Sürgős" else "") + "  ✕",
                    color = REQUEST_ORANGE,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { tag = noTag }.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
            Composer(
                onNudge = if (chatId == FAMILY_CHAT) null else ({
                    Repo.sendText(chatId, NUDGE_TEXT, null, ::toast)
                }),
                isTagged = tag.to.isNotEmpty(),
                onTag = if (chatId == FAMILY_CHAT) ({ isTagging = !isTagging }) else null,
                onSchedule = { text, at ->
                    ScheduledSend.plan(context, chatId, text, at)
                    toast("Időzítve: ${listTimeLabel(at)} ${timeLabel(at)}")
                },
                chatId = chatId,
                isBusy = isBusy,
                onText = { text ->
                    val edited = editing
                    if (edited != null) {
                        Repo.editMessage(
                            chatId, edited.id, text, isLast = edited.id == newestId, onError = ::toast
                        )
                        editing = null
                    } else {
                        if (tag.to.isEmpty()) {
                            Repo.sendText(chatId, text, replying?.id, ::toast)
                        } else {
                            Repo.sendRequest(text, replying?.id, tag, ::toast)
                            tag = noTag
                            isTagging = false
                        }
                        replying = null
                    }
                },
                replying = replying?.let {
                    authorName(it.sender, me, names) to previewText(it.kind, it.text)
                },
                editing = editing,
                onCancel = {
                    replying = null
                    editing = null
                },
                onImage = { uri -> editedImage = uri.toString() },
                onMedia = { uris -> pendingMedia = uris },
                onFile = { uri, name -> Uploads.send(context, chatId, uri, name) },
                onVoice = { bytes, duration ->
                    launchTask {
                        Repo.sendMedia(context, chatId, Kind.AUDIO, bytes, duration, ::toast)
                    }
                },
                onSticker = { bytes ->
                    launchTask {
                        Repo.sendMedia(context, chatId, Kind.IMAGE, bytes, 0, ::toast, STICKER)
                    }
                },
                onLocation = { minutes ->
                    launchTask {
                        val location = CurrentLocation.get(context)
                        if (location == null) {
                            toast("Nem sikerült. Be van kapcsolva a helymeghatározás?")
                        } else if (minutes == 0) {
                            Repo.sendLocation(
                                chatId, location.latitude, location.longitude, ::toast
                            )
                        } else {
                            val until = System.currentTimeMillis() + minutes * 60_000L
                            val id = Repo.sendLiveLocation(
                                chatId, location.latitude, location.longitude, until, ::toast
                            )
                            LiveLocationService.start(context, chatId, id, until)
                        }
                    }
                },
                toast = ::toast
            )
        }
    }

    selected?.let { message ->
        MessageActions(
            message = message,
            me = me,
            names = names,
            onReact = { emoji ->
                Repo.react(chatId, message.id, emoji.takeIf { message.reactions[me] != it })
                selected = null
            },
            onDelete = {
                Repo.deleteMessage(
                    context, chatId, message, isLast = message.id == newestId, onError = ::toast
                )
                selected = null
            },
            onDismiss = { selected = null },
            onReply = {
                editing = null
                replying = message
                selected = null
            },
            onEdit = {
                replying = null
                editing = message
                selected = null
            },
            onForward = {
                forwarding = listOf(message)
                selected = null
            },
            seen = if (message.sender != me) emptyList() else
                seenBy(message.createdAt, chat.readAt, me).mapNotNull { uid ->
                    val at = chat.readAt[uid] ?: return@mapNotNull null
                    names[uid]?.let { "$it · utoljára ${listTimeLabel(at)}" +
                        if (dateOf(at) == LocalDate.now()) "-kor nézte" else " nézte" }
                },
            onSaveSticker = if (message.isSticker) ({
                selected = null
                launchTask {
                    saveSticker(context, Repo.loadMedia(context, chatId, message.id).readBytes())
                    toast("Elmentve a matricáid közé")
                }
            }) else null,
            onShare = if (message.kind == Kind.IMAGE || message.kind == Kind.AUDIO ||
                message.kind == Kind.FILE) ({
                selected = null
                launchTask { shareOut(context, chatId, message) }
            }) else null,
            onSave = if (!message.isSavable || message.isSticker) null else ({
                saveToPhone(context, chatId, listOf(message))
                selected = null
            }),
            onSaveAlbum = albums(messages).values.firstOrNull { group -> group.any { it.id == message.id } }
                ?.let { group ->
                    ({
                        saveToPhone(context, chatId, group)
                        selected = null
                    })
                },
            onCopyImage = if (message.kind != Kind.IMAGE || message.isSticker) null else ({
                copyImage(context, chatId, message.id)
                selected = null
            }),
            onWallpaper = if (message.kind != Kind.IMAGE || message.isSticker) null else ({
                useAsWallpaper(context, chatId, message.id)
                selected = null
            }),
            onSelect = {
                picked = setOf(message.id)
                selected = null
            },
            isPinned = message.id in pins,
            onPin = {
                Repo.setPinned(chatId, message.id, message.id !in pins, ::toast)
                selected = null
            }
        )
    }
    val profile = members.firstOrNull { it.uid == other }
    if (showProfile && profile != null) {
        ProfileDialog(
            member = profile,
            status = presenceLabel(presence, now),
            chatId = chatId,
            onCall = { isVideo ->
                showProfile = false
                context.startActivity(Calls.intent(context, profile.uid, profile.name, isVideo))
            },
            onOpenImage = {
                showProfile = false
                openImage = it
            },
            onSearch = {
                showProfile = false
                pool = null
                query = ""
            },
            onColors = {
                showProfile = false
                showColors = true
            },
            onDismiss = { showProfile = false }
        )
    }
    if (forwarding.isNotEmpty()) {
        val targets = listOf(FAMILY_CHAT to "Család", savedChatId(me) to "🔖 Mentett üzenetek") +
            members.filter { it.uid != me }.map { directChatId(me, it.uid) to it.name }
        ForwardDialog(targets.filter { it.first != chatId }, onDismiss = { forwarding = emptyList() }) { target ->
            val chosen = forwarding
            forwarding = emptyList()
            launchTask {
                for (message in chosen) {
                    when (message.kind) {
                        Kind.TEXT -> Repo.sendText(target, message.text, null, ::toast)
                        Kind.LOCATION -> {
                            val lat = message.lat
                            val lng = message.lng
                            if (lat != null && lng != null) Repo.sendLocation(target, lat, lng, ::toast)
                        }
                        Kind.IMAGE, Kind.AUDIO, Kind.FILE -> {
                            val bytes = Repo.loadMedia(context, chatId, message.id, message.parts)
                                .readBytes()
                            Repo.sendMedia(
                                context, target, message.kind, bytes, message.durationMs, ::toast,
                                message.text
                            )
                        }
                    }
                }
                toast("Továbbítva")
            }
        }
    }
    if (isPickingDate) {
        DateJump(onDismiss = { isPickingDate = false }) { dayStart ->
            isPickingDate = false
            launchTask {
                val found = Repo.firstMessageSince(chatId, dayStart)
                if (found == null) toast("Ezen a napon és azóta nincs üzenet.") else jumpTo = found
            }
        }
    }
    if (showColors) ColorSheet(chatId) { showColors = false }
    editedImage?.let { image ->
        ImageEditor(Uri.parse(image), onDismiss = { editedImage = null }) { bytes ->
            editedImage = null
            launchTask { Repo.sendMedia(context, chatId, Kind.IMAGE, bytes, 0, ::toast) }
        }
    }
    if (showImages) ChatImages(chatId, onOpen = { openImage = it }, onDismiss = { showImages = false })
    openImage?.let { message ->
        FullImage(chatId, message.id) { openImage = null }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Composer(
    chatId: String,
    isBusy: Boolean,
    onText: (String) -> Unit,
    onSchedule: (String, Long) -> Unit,
    onImage: (Uri) -> Unit,
    onMedia: (List<Uri>) -> Unit,
    onFile: (Uri, String?) -> Unit,
    onVoice: (ByteArray, Long) -> Unit,
    onLocation: (Int) -> Unit,
    onSticker: (ByteArray) -> Unit,
    toast: (String) -> Unit,
    onNudge: (() -> Unit)?,
    replying: Pair<String, String>?,
    editing: Message?,
    onCancel: () -> Unit,
    isTagged: Boolean = false,
    onTag: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var text by rememberSaveable(chatId) { mutableStateOf("") }
    // Szerkesztéskor a régi szöveg kerül a mezőbe, a félbehagyott vázlat pedig megmarad
    var draft by rememberSaveable(chatId) { mutableStateOf("") }
    var editedId by rememberSaveable(chatId) { mutableStateOf<String?>(null) }
    LaunchedEffect(editing?.id) {
        if (editing != null) {
            if (editedId == null) draft = text
            editedId = editing.id
            text = editing.text
        } else if (editedId != null) {
            editedId = null
            text = draft
        }
    }
    // Gépelés jelzése, legfeljebb 4 másodpercenként egy írással
    var sentTypingAt by remember { mutableLongStateOf(0L) }
    fun stopTyping() {
        if (sentTypingAt != 0L) {
            sentTypingAt = 0
            Repo.setTyping(chatId, false)
        }
    }
    LaunchedEffect(text) {
        if (sentTypingAt != 0L) {
            delay(5_000)
            stopTyping()
        }
    }
    LifecycleResumeEffect(chatId) { onPauseOrDispose { stopTyping() } }
    var isMenuOpen by remember { mutableStateOf(false) }
    var isPickingSticker by remember { mutableStateOf(false) }
    var isMakingSticker by rememberSaveable { mutableStateOf(false) }
    var liveMinutes by rememberSaveable { mutableIntStateOf(0) }
    var isScheduling by remember { mutableStateOf(false) }
    var isAskingLocation by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    // A mező a kurzor helyét is tudja, ez a saját billentyűzethez kell
    var field by remember(chatId) { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    val shown = if (field.text == text) field else TextFieldValue(text, TextRange(text.length))
    val ownKeyboard = Options.keyboard != KeyboardStyle.SYSTEM
    var isKeyboardOpen by rememberSaveable(chatId) { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val taps = remember { MutableInteractionSource() }
    // Ez az ablakjelző biztosan távol tartja a telefon billentyűzetét
    val window = remember(context) {
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull()?.window
    }
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    fun blockSystemKeyboard(block: Boolean) {
        if (block) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
            softwareKeyboard?.hide()
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
        }
    }
    DisposableEffect(ownKeyboard) {
        blockSystemKeyboard(ownKeyboard && isFocused)
        onDispose { blockSystemKeyboard(false) }
    }
    LaunchedEffect(taps, ownKeyboard) {
        taps.interactions.collect {
            if (it is PressInteraction.Release && ownKeyboard) {
                blockSystemKeyboard(true)
                isKeyboardOpen = true
                isMenuOpen = false
            }
        }
    }
    fun typingChanged() {
        val time = System.currentTimeMillis()
        if (text.isBlank() && editing == null) {
            stopTyping()
        } else if (Options.sendTyping && editing == null && time - sentTypingAt > 4_000) {
            sentTypingAt = time
            Repo.setTyping(chatId, true)
        }
    }
    fun sendNow() {
        if (text.isBlank()) return
        stopTyping()
        Options.learnWords(context, text)
        onText(text.trim())
        // Szerkesztés után a vázlat tér vissza, azt nem szabad törölni
        if (editing == null) text = ""
    }
    var elapsed by remember { mutableLongStateOf(0L) }
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    val recorder = remember { VoiceRecorder(context) }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }

    fun startRecording() {
        try {
            recorder.start()
            elapsed = 0
            isRecording = true
        } catch (e: Exception) {
            toast("A mikrofon most nem használható.")
        }
    }

    fun finishRecording() {
        isRecording = false
        val result = recorder.finish()
        if (result == null) toast("Túl rövid felvétel.") else onVoice(result.first, result.second)
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            elapsed = recorder.elapsedMs
            if (elapsed >= MAX_VOICE_MS) finishRecording()
            delay(200)
        }
    }
    // Háttérben az Android elnémítaná a mikrofont, ezért ott nem folytatjuk
    LifecycleResumeEffect(Unit) {
        onPauseOrDispose {
            if (isRecording) {
                isRecording = false
                recorder.cancel()
            }
        }
    }

    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        // Egy kép a szerkesztőbe megy, a több vagy a videó rögtön elküldődik
        val single = uris.singleOrNull()
        if (single != null && context.contentResolver.getType(single)?.startsWith("video/") != true) {
            onImage(single)
        } else if (uris.isNotEmpty()) {
            onMedia(uris)
        }
    }
    var videoUri by rememberSaveable { mutableStateOf<String?>(null) }
    val videoCamera = rememberLauncherForActivityResult(
        ActivityResultContracts.CaptureVideo()
    ) { isTaken -> videoUri?.let { if (isTaken) onMedia(listOf(Uri.parse(it))) } }
    fun recordVideo() {
        val uri = newCameraUri(context, "video.mp4")
        videoUri = uri.toString()
        runCatching { videoCamera.launch(uri) }.onFailure { toast("Nem található kamera app.") }
    }
    val videoPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) recordVideo() else toast("A videóhoz engedélyezd a kamerát.")
    }
    val contact = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        // A névjegyzék csak a kiválasztott számot adja át, ehhez nem kell engedély
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null, null
            )?.use {
                if (it.moveToFirst() && editing == null) onText("👤 ${it.getString(0)}\n${it.getString(1)}")
            }
        }.onFailure { toast("Ezt a névjegyet nem sikerült beolvasni.") }
    }
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onFile(uri, null) }
    val scanner = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pdf = scannedPdf(result.data)
        if (pdf != null) onFile(pdf, scanName())
    }
    val camera = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { isTaken -> cameraUri?.let { if (isTaken) onImage(Uri.parse(it)) } }
    fun takePhoto() {
        val uri = newCameraUri(context)
        cameraUri = uri.toString()
        runCatching { camera.launch(uri) }.onFailure { toast("Nem található kamera app.") }
    }
    val cameraPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) takePhoto() else toast("A fényképezéshez engedélyezd a kamerát.")
    }
    val microphone = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        toast(
            if (isGranted) "Most már felvehetsz hangüzenetet."
            else "A hangüzenethez engedélyezd a mikrofont."
        )
    }
    val dictation = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (heard != null) {
            val said = if (Options.onlyCapitals) heard.uppercase() else heard
            val space = if (text.isEmpty() || text.last().isWhitespace()) "" else " "
            text = (text + space + said).take(4000)
            typingChanged()
        }
    }
    fun dictate() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hu-HU")
        runCatching { dictation.launch(intent) }
            .onFailure { toast("Ezen a telefonon nincs beszédfelismerő.") }
    }
    val location = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) onLocation(liveMinutes)
        else toast("A hely küldéséhez engedélyezd a helymeghatározást.")
    }

    if (isRecording) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                isRecording = false
                recorder.cancel()
            }) {
                Icon(Icons.Outlined.Delete, contentDescription = "Felvétel elvetése")
            }
            Text("Felvétel: ${durationLabel(elapsed)}", modifier = Modifier.weight(1f))
            IconButton(onClick = ::finishRecording) {
                Icon(
                    Icons.AutoMirrored.Outlined.Send,
                    contentDescription = "Hangüzenet küldése",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        return
    }

    val banner = when {
        editing != null -> "Üzenet szerkesztése" to editing.text
        replying != null -> "Válasz: ${replying.first}" to replying.second
        else -> null
    }
    if (banner != null) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    banner.first,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(banner.second, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onCancel) {
                Icon(Icons.Outlined.Close, contentDescription = "Mégse")
            }
        }
    }

    if (isMenuOpen) {
        AttachTiles(
            // Szerkesztés közben nincs gyorsválasz, mert az a régi üzenetet írná felül
            onQuickReply = if (editing != null) null else { reply ->
                isMenuOpen = false
                onText(reply)
            },
            onGallery = {
                isMenuOpen = false
                gallery.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            },
            onCamera = {
                isMenuOpen = false
                if (hasPermission(context, Manifest.permission.CAMERA)) takePhoto()
                else cameraPermission.launch(Manifest.permission.CAMERA)
            },
            onLocation = {
                isMenuOpen = false
                isAskingLocation = true
            },
            onFile = {
                isMenuOpen = false
                filePicker.launch(arrayOf("*/*"))
            },
            onScan = {
                isMenuOpen = false
                startScan(context, toast) { request -> scanner.launch(request) }
            },
            onSticker = {
                isMenuOpen = false
                isPickingSticker = true
            },
            onVideo = {
                isMenuOpen = false
                if (hasPermission(context, Manifest.permission.CAMERA)) recordVideo()
                else videoPermission.launch(Manifest.permission.CAMERA)
            },
            onContact = {
                isMenuOpen = false
                runCatching {
                    contact.launch(
                        Intent(Intent.ACTION_PICK)
                            .setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE)
                    )
                }.onFailure { toast("Nem található névjegyzék.") }
            }
        )
    }
    BackHandler(enabled = isMenuOpen) { isMenuOpen = false }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 3.dp
    ) {
        Row(
            modifier = Modifier.padding(6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            RoundButton(
                icon = if (isMenuOpen) Icons.Outlined.Close else Icons.Outlined.Add,
                label = "Kép vagy hely küldése",
                isFilled = false,
                enabled = !isBusy,
                onClick = { isMenuOpen = !isMenuOpen }
            )
            Box(modifier = Modifier.weight(1f)) {
            InterceptPlatformTextInput(
                interceptor = { request, next ->
                    // Saját billentyűzetnél a telefoné nem jön fel, a kurzor megmarad
                    if (ownKeyboard) awaitCancellation() else next.startInputMethod(request)
                }
            ) {
                TextField(
                    value = shown,
                    onValueChange = { value ->
                        // Az „Enter küld” az új sor jeléből veszi észre a küldést
                        val isEnter = Options.enterSends && value.text.length == text.length + 1 &&
                            value.text.count { c -> c == '\n' } == text.count { c -> c == '\n' } + 1
                        if (isEnter) {
                            sendNow()
                            return@TextField
                        }
                        val isTyped = value.text != text
                        field = if (value.text.length > 4000) TextFieldValue(value.text.take(4000), TextRange(4000))
                        else value
                        text = field.text
                        if (isTyped) typingChanged()
                    },
                    placeholder = { Text("Üzenet") },
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(
                        capitalization = if (Options.capitalize) KeyboardCapitalization.Sentences
                        else KeyboardCapitalization.None
                    ),
                    trailingIcon = if (ownKeyboard || !isFocused) null else ({
                        Text(
                            "🎹",
                            modifier = Modifier.clickable {
                                focus.clearFocus()
                                Options.setKeyboard(context, KeyboardStyle.CLEAN)
                                isKeyboardOpen = false
                            }.padding(8.dp)
                        )
                    }),
                    interactionSource = taps,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth().onFocusChanged {
                        isFocused = it.isFocused
                        blockSystemKeyboard(ownKeyboard && it.isFocused)
                    }
                )
            }
            }
            if (onTag != null && editing == null) {
                RoundButton(Icons.Outlined.PushPin, "Kinek fontos?", isFilled = isTagged, onClick = onTag)
            }
            if (text.isBlank() && editing == null) {
                // Gyors kamera: egy koppintás, fényképezés, küldés
                RoundButton(Icons.Outlined.PhotoCamera, "Gyors fénykép", isFilled = false, enabled = !isBusy) {
                    if (hasPermission(context, Manifest.permission.CAMERA)) takePhoto()
                    else cameraPermission.launch(Manifest.permission.CAMERA)
                }
            }
            if (text.isBlank()) {
                RoundButton(Icons.Outlined.Mic, "Hangüzenet felvétele", isFilled = true, enabled = !isBusy) {
                    if (hasPermission(context, Manifest.permission.RECORD_AUDIO)) startRecording()
                    else microphone.launch(Manifest.permission.RECORD_AUDIO)
                }
            } else {
                RoundButton(
                    Icons.AutoMirrored.Outlined.Send, "Küldés", isFilled = true,
                    // Hosszan nyomva időzíthető
                    onLongClick = if (editing == null) ({ isScheduling = true }) else null
                ) { sendNow() }
            }
        }
    }

    if (ownKeyboard && isKeyboardOpen && !isMenuOpen) {
        BackHandler { isKeyboardOpen = false }
        ChatKeyboard(
            typed = Typed(shown.text, shown.selection.start, shown.selection.end),
            onTyped = { typed ->
                val changedText = typed.text != text
                val limited = typed.text.take(4000)
                field = TextFieldValue(
                    limited,
                    TextRange(typed.start.coerceAtMost(limited.length), typed.end.coerceAtMost(limited.length))
                )
                text = limited
                if (changedText) typingChanged()
            },
            actions = KeyboardActions(
                send = ::sendNow,
                sticker = { if (!isBusy) isPickingSticker = true },
                photo = {
                    if (!isBusy) {
                        if (hasPermission(context, Manifest.permission.CAMERA)) takePhoto()
                        else cameraPermission.launch(Manifest.permission.CAMERA)
                    }
                },
                voice = {
                    if (!isBusy) {
                        if (hasPermission(context, Manifest.permission.RECORD_AUDIO)) startRecording()
                        else microphone.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                dictate = ::dictate,
                nudge = onNudge,
                close = { isKeyboardOpen = false },
                toSystem = {
                    focus.clearFocus()
                    isKeyboardOpen = false
                    Options.setKeyboard(context, KeyboardStyle.SYSTEM)
                }
            )
        )
    }

    if (isScheduling) {
        ScheduleDialog(onDismiss = { isScheduling = false }) { at ->
            isScheduling = false
            if (at > System.currentTimeMillis() && text.isNotBlank()) {
                stopTyping()
                onSchedule(text.trim(), at)
                text = ""
            } else {
                toast("Jövőbeli időpontot válassz.")
            }
        }
    }

    if (isPickingSticker) {
        StickerDialog(
            onSend = {
                isPickingSticker = false
                onSticker(it)
            },
            onNew = {
                isPickingSticker = false
                isMakingSticker = true
            },
            onDismiss = { isPickingSticker = false }
        )
    }
    if (isMakingSticker) {
        StickerMaker {
            isMakingSticker = false
            isPickingSticker = true
        }
    }

    if (isAskingLocation) {
        fun send(minutes: Int) {
            isAskingLocation = false
            liveMinutes = minutes
            location.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
        AlertDialog(
            onDismissRequest = { isAskingLocation = false },
            title = { Text("Hol vagy?") },
            text = {
                Column {
                    TextButton(onClick = { send(0) }) { Text("📍 Egyszer elküldöm") }
                    TextButton(onClick = { send(15) }) { Text("📡 Élőben 15 percig") }
                    TextButton(onClick = { send(60) }) { Text("📡 Élőben 1 óráig") }
                    Text(
                        "Élő megosztásnál értesítés látszik, onnan bármikor leállíthatod.",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { isAskingLocation = false }) { Text("Mégse") }
            }
        )
    }
}

private fun authorName(uid: String?, me: String, names: Map<String, String>): String =
    if (uid == me) "Te" else names[uid] ?: "Volt tag"

@Composable
private fun ChatBackground(partnerPhoto: ByteArray?) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    when (Look.wallpaper) {
        Wallpaper.NONE -> Unit
        Wallpaper.TINT -> Box(
            Modifier.fillMaxSize().background(colors.primaryContainer.copy(alpha = 0.35f))
        )
        Wallpaper.GRADIENT -> Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(colors.background, colors.primaryContainer.copy(alpha = 0.7f))
                )
            )
        )
        Wallpaper.PARTNER -> {
            val bitmap = remember(partnerPhoto?.contentHashCode()) { partnerPhoto?.let(Images::fromBytes) }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Halvány fátyol, hogy az üzenetek olvashatók maradjanak
                Box(Modifier.fillMaxSize().background(colors.background.copy(alpha = 0.45f)))
            }
        }
        Wallpaper.PHOTO -> {
            LaunchedEffect(Unit) { runCatching { Look.loadPhoto(context) } }
            Look.photo?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun SearchResults(
    query: String,
    pool: List<Message>?,
    me: String,
    names: Map<String, String>,
    modifier: Modifier,
    onOpen: (String) -> Unit
) {
    if (pool == null) {
        Column(modifier = modifier.fillMaxWidth()) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        return
    }
    val found = remember(pool, query) { searchMessages(pool, query) }
    LazyColumn(modifier = modifier.fillMaxWidth()) {
        if (found.isEmpty()) {
            item {
                Text(
                    if (query.trim().length < 2) "Írj be legalább 2 betűt." else "Nincs találat.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            }
        }
        items(found, key = { it.id }) { message ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(message.id) }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    "${authorName(message.sender, me, names)} · ${dayLabel(dateOf(message.createdAt))} " +
                        timeLabel(message.createdAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(message.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun hasPermission(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private fun newCameraUri(context: Context, name: String = "foto.jpg"): Uri {
    val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, name)
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}

fun openMap(context: Context, lat: Double, lng: Double) {
    val point = "$lat,$lng"
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$point?q=$point")))
    }.onFailure {
        runCatching {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.openstreetmap.org/?mlat=$lat&mlon=$lng#map=17/$lat/$lng")
                )
            )
        }
    }
}
