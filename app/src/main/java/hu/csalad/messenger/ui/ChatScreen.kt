package hu.csalad.messenger.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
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
import hu.csalad.messenger.data.Chat
import hu.csalad.messenger.data.CurrentLocation
import hu.csalad.messenger.data.FAMILY_CHAT
import hu.csalad.messenger.data.Images
import hu.csalad.messenger.data.Kind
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
import kotlinx.coroutines.launch
import java.io.File

private const val PAGE = 50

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
                    Column {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (chatId == FAMILY_CHAT) {
                            Text(
                                members.joinToString { if (it.uid == me) "te" else it.name },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Vissza")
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
            val lastOwn = messages.firstOrNull { it.sender == me && it.kind != Kind.DELETED }?.id
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.weight(1f).fillMaxWidth(),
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
                            )
                        }
                        val seen = seenBy(message.createdAt, chat.readAt, message.sender)
                            .filter { it in names }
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
                            onOpenImage = { openImage = message }
                        )
                    }
                }
            }
            if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Composer(
                chatId = chatId,
                isBusy = isBusy,
                onText = { Repo.sendText(chatId, it, ::toast) },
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
            onDismiss = { selected = null }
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
    toast: (String) -> Unit
) {
    val context = LocalContext.current
    var text by rememberSaveable(chatId) { mutableStateOf("") }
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
                    val uri = newCameraUri(context)
                    cameraUri = uri.toString()
                    runCatching { camera.launch(uri) }
                        .onFailure { toast("Nem található kamera app.") }
                })
                DropdownMenuItem(text = { Text("Hol vagyok most") }, onClick = {
                    isMenuOpen = false
                    isAskingLocation = true
                })
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(4000) },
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
            IconButton(onClick = {
                onText(text.trim())
                text = ""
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
