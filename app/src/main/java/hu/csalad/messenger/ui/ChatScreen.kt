package hu.csalad.messenger.ui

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
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import hu.csalad.messenger.data.seenBy
import hu.csalad.messenger.service.Notifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.io.File

private const val PAGE = 50
private const val SEARCH_LIMIT = 1000

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(me: String, chatId: String, members: List<Member>, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val names = members.associate { it.uid to it.name }
    val other = otherMember(chatId, me)
    val title = if (other == null) "Család" else names[other] ?: "Volt tag"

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
    var openImage by remember { mutableStateOf<Message?>(null) }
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val search = query
                    if (search != null) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { query = it },
                            placeholder = { Text("Keresés az üzenetekben") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val partner = members.firstOrNull { it.uid == other }
                            if (partner != null) {
                                Avatar(partner.name, memberColor(partner.uid), 36.dp, partner.photo)
                                Spacer(Modifier.width(10.dp))
                            }
                            Column {
                                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (status != null) {
                                    Text(
                                        status,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (typing.isNotEmpty()) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (query != null) query = null else onBack() }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Vissza")
                    }
                },
                actions = {
                    if (query == null) {
                        if (other != null) {
                            IconButton(onClick = {
                                context.startActivity(Calls.intent(context, other, title, false))
                            }) {
                                Icon(Icons.Outlined.Call, contentDescription = "Hanghívás")
                            }
                            IconButton(onClick = {
                                context.startActivity(Calls.intent(context, other, title, true))
                            }) {
                                Icon(Icons.Outlined.Videocam, contentDescription = "Videóhívás")
                            }
                        }
                        IconButton(onClick = { pool = null; query = "" }) {
                            Icon(Icons.Outlined.Search, contentDescription = "Keresés")
                        }
                    }
                }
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
            if (pinned.isNotEmpty() && query == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable {
                            if (pinned.size == 1) jumpTo = pinned.first().id else showPins = true
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("📌", modifier = Modifier.padding(end = 10.dp))
                    Text(
                        previewText(pinned.first().kind, pinned.first().text),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (pinned.size > 1) {
                        Text("+${pinned.size - 1}", color = MaterialTheme.colorScheme.primary)
                    }
                }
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
            val lastOwn = messages.firstOrNull { it.sender == me && it.kind != Kind.DELETED }?.id
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            ChatBackground()
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                    // A lista fordított: a következő elem az eggyel régebbi üzenet
                    val older = messages.getOrNull(index + 1)
                    val day = dateOf(message.createdAt)
                    val isNewDay = older == null || dateOf(older.createdAt) != day
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (isNewDay) {
                            Text(
                                dayLabel(day),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(vertical = 12.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                        val seen = seenBy(message.createdAt, chat.readAt, message.sender)
                            .filter { it in names }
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
                        MessageBubble(
                            message = message,
                            chatId = chatId,
                            isMine = message.sender == me,
                            senderName = (names[message.sender] ?: "Volt tag").takeIf {
                                chatId == FAMILY_CHAT && message.sender != me &&
                                    (isNewDay || older?.sender != message.sender)
                            },
                            seenText = if (message.id != lastOwn || seen.isEmpty()) null
                            else if (chatId != FAMILY_CHAT) "Látta"
                            else if (seen.size >= members.size - 1) "Mindenki látta"
                            else "Látta: " + seen.joinToString { names[it].orEmpty() },
                            player = player,
                            onLongPress = { selected = message },
                            onOpenImage = { openImage = message },
                            quoted = quoted,
                            quotedName = authorName(quoted?.sender, me, names),
                            onQuoteClick = { jumpTo = replyId },
                            isHighlighted = highlighted == message.id
                        )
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
            }
            if (typing.isNotEmpty()) {
                Text(
                    if (other != null) "${typing.first()} éppen ír…"
                    else "${typing.joinToString()} éppen ír…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 12.dp, bottom = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
            if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Composer(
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
                        Repo.sendText(chatId, text, replying?.id, ::toast)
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
                onImage = { uri ->
                    launchTask {
                        val bytes = Images.compress(context, uri)
                        Repo.sendMedia(context, chatId, Kind.IMAGE, bytes, 0, ::toast)
                    }
                },
                onVoice = { bytes, duration ->
                    launchTask {
                        Repo.sendMedia(context, chatId, Kind.AUDIO, bytes, duration, ::toast)
                    }
                },
                onLocation = {
                    launchTask {
                        val location = CurrentLocation.get(context)
                        if (location == null) {
                            toast("Nem sikerült. Be van kapcsolva a helymeghatározás?")
                        } else {
                            Repo.sendLocation(
                                chatId, location.latitude, location.longitude, ::toast
                            )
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
            isPinned = message.id in pins,
            onPin = {
                Repo.setPinned(chatId, message.id, message.id !in pins, ::toast)
                selected = null
            }
        )
    }
    openImage?.let { message ->
        FullImage(chatId, message.id) { openImage = null }
    }
}

@Composable
private fun Composer(
    chatId: String,
    isBusy: Boolean,
    onText: (String) -> Unit,
    onImage: (Uri) -> Unit,
    onVoice: (ByteArray, Long) -> Unit,
    onLocation: () -> Unit,
    toast: (String) -> Unit,
    replying: Pair<String, String>?,
    editing: Message?,
    onCancel: () -> Unit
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
    var isAskingLocation by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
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
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onImage(uri) }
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
    val location = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) onLocation()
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

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Box {
            IconButton(onClick = { isMenuOpen = true }, enabled = !isBusy) {
                Icon(Icons.Outlined.Add, contentDescription = "Kép vagy hely küldése")
            }
            DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                DropdownMenuItem(text = { Text("Kép a galériából") }, onClick = {
                    isMenuOpen = false
                    gallery.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                })
                DropdownMenuItem(text = { Text("Fényképezés") }, onClick = {
                    isMenuOpen = false
                    if (hasPermission(context, Manifest.permission.CAMERA)) takePhoto()
                    else cameraPermission.launch(Manifest.permission.CAMERA)
                })
                DropdownMenuItem(text = { Text("Hol vagyok most") }, onClick = {
                    isMenuOpen = false
                    isAskingLocation = true
                })
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it.take(4000)
                val time = System.currentTimeMillis()
                if (text.isBlank() && editing == null) {
                    stopTyping()
                } else if (editing == null && time - sentTypingAt > 4_000) {
                    sentTypingAt = time
                    Repo.setTyping(chatId, true)
                }
            },
            placeholder = { Text("Üzenet") },
            maxLines = 5,
            shape = RoundedCornerShape(24.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.weight(1f)
        )
        if (text.isBlank()) {
            IconButton(enabled = !isBusy, onClick = {
                if (hasPermission(context, Manifest.permission.RECORD_AUDIO)) startRecording()
                else microphone.launch(Manifest.permission.RECORD_AUDIO)
            }) {
                Icon(Icons.Outlined.Mic, contentDescription = "Hangüzenet felvétele")
            }
        } else {
            IconButton(enabled = text.isNotBlank(), onClick = {
                stopTyping()
                onText(text.trim())
                // Szerkesztés után a vázlat tér vissza, azt nem szabad törölni
                if (editing == null) text = ""
            }) {
                Icon(
                    Icons.AutoMirrored.Outlined.Send,
                    contentDescription = "Küldés",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    if (isAskingLocation) {
        AlertDialog(
            onDismissRequest = { isAskingLocation = false },
            title = { Text("Elküldöd, hol vagy most?") },
            text = { Text("Egyszer küldi el a mostani helyedet, utána nem követ.") },
            confirmButton = {
                TextButton(onClick = {
                    isAskingLocation = false
                    location.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }) { Text("Küldés") }
            },
            dismissButton = {
                TextButton(onClick = { isAskingLocation = false }) { Text("Mégse") }
            }
        )
    }
}

private fun authorName(uid: String?, me: String, names: Map<String, String>): String =
    if (uid == me) "Te" else names[uid] ?: "Volt tag"

@Composable
private fun ChatBackground() {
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

private fun newCameraUri(context: Context): Uri {
    val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, "foto.jpg")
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
