package hu.csalad.messenger.ui

import hu.csalad.messenger.data.theirStops
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.WindowInsets
import hu.csalad.messenger.data.missedCall
import hu.csalad.messenger.data.phoneNumbers
import androidx.compose.foundation.gestures.detectTapGestures
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.LaunchedEffect
import hu.csalad.messenger.data.parseFormat
import java.io.File
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import hu.csalad.messenger.data.isVideoName
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import hu.csalad.messenger.data.Member
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import hu.csalad.messenger.data.Images
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Look
import hu.csalad.messenger.data.ColorChoice
import hu.csalad.messenger.data.Options
import hu.csalad.messenger.data.isOnlyEmoji
import hu.csalad.messenger.data.sizeLabel
import androidx.compose.ui.graphics.luminance
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.VoicePlayer
import hu.csalad.messenger.data.durationLabel
import hu.csalad.messenger.data.previewText
import hu.csalad.messenger.data.reactionCounts
import hu.csalad.messenger.data.timeLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val EMOJIS = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: Message,
    chatId: String,
    isMine: Boolean,
    senderName: String?,
    author: Member?,
    showAvatar: Boolean,
    chatColor: ColorChoice?,
    readers: List<Member>,
    player: VoicePlayer,
    onLongPress: () -> Unit,
    onOpenImage: () -> Unit,
    quoted: Message? = null,
    quotedName: String = "",
    onQuoteClick: () -> Unit = {},
    isHighlighted: Boolean = false,
    onDoubleTap: () -> Unit = {},
    onSwipeReply: () -> Unit = {},
    heardBy: List<String> = emptyList(),
    /** Ha több képet küldtek egyszerre, a legrégebbivel kezdve. */
    album: List<Message>? = null,
    onAlbumOpen: (Message) -> Unit = {},
    onAlbumLongPress: (Message) -> Unit = {},
    requestView: RequestView? = null,
    /** Visszahívás a nem fogadott hívásnál; a jelző igaz, ha videóhívás. */
    onCallBack: ((Boolean) -> Unit)? = null,
    /** A saját, nem fogadott hívás után: szóljon, ha a másik elérhető. */
    onRemindOnline: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var showTime by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    val replyAt = with(LocalDensity.current) { 56.dp.toPx() }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var askInstall by remember { mutableStateOf(false) }
    val openAttached: () -> Unit = {
        scope.launch {
            try {
                if (message.parts > 0 && Repo.cachedSize(context, message.id) == 0L) {
                    Toast.makeText(context, "Letöltés…", Toast.LENGTH_SHORT).show()
                }
                openFile(context, chatId, message.id, message.text, message.parts)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, Repo.describe(e), Toast.LENGTH_LONG).show()
            }
        }
    }
    if (askInstall) {
        AlertDialog(
            onDismissRequest = { askInstall = false },
            title = { Text("Telepítő fájl") },
            text = {
                Text("${message.text}\n\nCsak akkor telepítsd, ha tudod, mi ez, és a küldő tényleg neked szánta.")
            },
            confirmButton = {
                TextButton(onClick = {
                    askInstall = false
                    openAttached()
                }) { Text("Megnyitás") }
            },
            dismissButton = { TextButton(onClick = { askInstall = false }) { Text("Mégse") } }
        )
    }
    // Jobbra húzva válasz az üzenetre
    val swipe = if (message.kind == Kind.DELETED) Modifier else Modifier.draggable(
        orientation = Orientation.Horizontal,
        state = rememberDraggableState { delta ->
            val next = (drag + delta).coerceIn(0f, replyAt * 1.3f)
            if (drag < replyAt && next >= replyAt) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            drag = next
        },
        onDragStopped = {
            if (drag >= replyAt) onSwipeReply()
            drag = 0f
        }
    )
    // A saját buborék a választott színt (vagy átmenetet) kapja, fehér betűvel
    val ink = if (chatColor == null) onFill() else Color.White
    // A magában álló emoji nagyban, buborék nélkül jelenik meg
    val isBig = Options.bigEmoji && message.kind == Kind.TEXT && message.replyTo == null &&
        isOnlyEmoji(message.text)
    val theirStops = if (isMine) null else Options.theirs(chatId)?.let { code -> theirStops(code).map { Color(it) } }
    // A betű színét az átmenet közepe dönti el
    val theirs = theirStops?.let { it[it.size / 2] }
    val background: Brush = when {
        isBig || message.isSticker -> SolidColor(Color.Transparent)
        isMine -> fillBrush(chatColor)
        theirStops != null && theirStops.size > 1 -> Brush.linearGradient(theirStops)
        else -> SolidColor(theirs ?: colors.surfaceContainer)
    }
    val theirInk = theirs?.let { if (it.luminance() < 0.4f) Color.White else Color(0xFF1A1A22) }
    val foreground = if (isMine) ink else theirInk ?: colors.onSurface
    val muted = if (isMine) ink.copy(alpha = 0.85f)
    else theirInk?.copy(alpha = 0.8f) ?: colors.onSurfaceVariant
    val corner = Look.bubble.corner.dp
    val tail = Look.bubble.tail.dp
    val shape = RoundedCornerShape(
        topStart = corner,
        topEnd = corner,
        bottomStart = if (isMine) corner else tail,
        bottomEnd = if (isMine) tail else corner
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Look.spacing.padding.dp)
            .then(swipe)
            .offset { IntOffset(drag.roundToInt(), 0) },
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        if (senderName != null) {
            Text(
                senderName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 46.dp, top = 6.dp, bottom = 2.dp)
            )
        }
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isMine) {
                Box(Modifier.size(28.dp)) {
                    if (showAvatar) {
                        val name = author?.name ?: "?"
                        Avatar(name, memberColor(message.sender), 28.dp, author?.photo, ring = false)
                    }
                }
            }
            Column(
                modifier = Modifier
                    .widthIn(max = 260.dp)
                    .shadow(if (isMine || isBig || message.isSticker) 0.dp else 1.dp, shape)
                    .clip(shape)
                    .background(background)
                    .border(
                        3.dp,
                        if (isHighlighted) colors.onSurface
                        else if (requestView != null && message.kind != Kind.DELETED &&
                            message.request?.isOpenFor(requestView.me) == true
                        ) REQUEST_ORANGE
                        else Color.Transparent,
                        shape
                    )
                    .combinedClickable(
                        onClick = {
                            when (message.kind) {
                                Kind.TEXT -> showTime = !showTime
                                Kind.IMAGE -> if (!message.isSticker) onOpenImage()
                                Kind.FILE -> if (isInstaller(message.text)) askInstall = true else openAttached()
                                Kind.LOCATION -> {
                                    val lat = message.lat
                                    val lng = message.lng
                                    if (lat != null && lng != null) openMap(context, lat, lng)
                                }
                            }
                        },
                        onDoubleClick = { if (message.kind != Kind.DELETED) onDoubleTap() },
                        onLongClick = { if (message.kind != Kind.DELETED) onLongPress() }
                    )
            ) {
                val inset = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                val request = message.request?.takeIf { message.kind == Kind.TEXT }
                if (request != null && requestView != null) RequestTag(request, requestView)
                if (message.replyTo != null && message.kind != Kind.DELETED) {
                    Column(
                        modifier = Modifier
                            .padding(start = 8.dp, end = 8.dp, top = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isMine) Color.Black.copy(alpha = 0.2f)
                                else if (theirs != null) Color.Black.copy(alpha = 0.12f)
                                else colors.surfaceContainerHighest
                            )
                            .clickable(onClick = onQuoteClick)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        if (quoted != null) {
                            Text(
                                quotedName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isMine) ink else theirInk ?: colors.primary
                            )
                        }
                        Text(
                            quoted?.let { previewText(it.kind, it.text) } ?: "Korábbi üzenet",
                            color = muted,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                when (message.kind) {
                    Kind.TEXT -> {
                        Text(
                            linked(message.text),
                            color = foreground,
                            fontSize = if (isBig) 46.sp else 15.sp,
                            lineHeight = if (isBig) 56.sp else 20.sp,
                            textDecoration = if (request?.isAllDone == true) TextDecoration.LineThrough else null,
                            modifier = inset
                        )
                        val missed = missedCall(message.text)
                        if (missed != null && !isMine && onCallBack != null) {
                            TextButton(onClick = { onCallBack(missed) }) {
                                Text("↩ Visszahívás", fontWeight = FontWeight.Bold, color = foreground)
                            }
                        }
                        if (missed != null && isMine && onRemindOnline != null) {
                            TextButton(onClick = onRemindOnline) {
                                Text("🔔 Szólj, ha elérhető", fontWeight = FontWeight.Bold, color = foreground)
                            }
                        }
                    }
                    Kind.IMAGE -> if (message.isSticker) {
                        Sticker(chatId, message.id)
                    } else if (album != null) {
                        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            album.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    pair.forEach { item ->
                                        Box(Modifier.size(116.dp)) {
                                            Thumbnail(chatId, item.id, { onAlbumLongPress(item) }) {
                                                onAlbumOpen(item)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Box(Modifier.padding(6.dp).clip(RoundedCornerShape(17.dp))) {
                            ChatImage(chatId, message.id)
                        }
                    }
                    Kind.AUDIO -> VoiceRow(chatId, message, player, isMine, foreground)
                    Kind.LOCATION -> Column(modifier = inset) {
                        LocationText(message, foreground)
                    }
                    Kind.FILE -> if (isVideoName(message.text)) {
                        VideoTile(message)
                    } else Column(modifier = inset) {
                        Text("📄 ${message.text}", color = foreground, fontWeight = FontWeight.SemiBold)
                        val size = if (message.size > 0) "${sizeLabel(message.size)} · " else ""
                        Text("${size}Koppints a megnyitáshoz", color = muted, fontSize = 13.sp)
                    }
                    Kind.DELETED -> Text(
                        "Törölt üzenet",
                        color = muted,
                        fontStyle = FontStyle.Italic,
                        modifier = inset
                    )
                    else -> Text(
                        "Ezt az üzenetet csak az app újabb verziója tudja megmutatni.",
                        color = foreground,
                        modifier = inset
                    )
                }
                if (request != null && requestView != null) {
                    RequestFooter(message, request, requestView, foreground)
                }
            }
            if (isMine) {
                Box(Modifier.size(28.dp)) {
                    if (showAvatar) {
                        val name = author?.name ?: "?"
                        Avatar(name, memberColor(message.sender), 28.dp, author?.photo, ring = false)
                    }
                }
            }
        }
        // A reakció és a jelzések a buborékhoz igazodnak, nem a képhez
        val indent = Modifier.padding(start = if (isMine) 0.dp else 34.dp, end = if (isMine) 34.dp else 0.dp)
        if (message.reactions.isNotEmpty()) {
            Text(
                reactionCounts(message.reactions)
                    .joinToString("  ") { (emoji, count) -> if (count > 1) "$emoji $count" else emoji },
                fontSize = 14.sp,
                modifier = indent
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainer)
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
                    .clickable(onClick = onLongPress)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        // Időpont koppintásra; a küldés és a szerkesztés jelzése mindig látszik
        val note = listOfNotNull(
            timeLabel(message.createdAt).takeIf { showTime },
            "szerkesztve".takeIf { message.isEdited && message.kind == Kind.TEXT },
            "küldés…".takeIf { isMine && message.isPending },
            "🎧 meghallgatta: ${heardBy.joinToString()}".takeIf { isMine && heardBy.isNotEmpty() }
        ).joinToString(" · ")
        if (note.isNotEmpty()) {
            Text(
                note,
                fontSize = 11.sp,
                color = colors.onSurfaceVariant,
                modifier = indent.padding(horizontal = 8.dp)
            )
        }
        if (readers.isNotEmpty()) {
            Row(
                modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                readers.forEach { reader ->
                    // A kép leírása a név, így a képernyőolvasó is megmondja, ki látta
                    Box(Modifier.semantics { contentDescription = "Látta: ${reader.name}" }) {
                        Avatar(reader.name, memberColor(reader.uid), 16.dp, reader.photo, ring = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun Sticker(chatId: String, messageId: String) {
    val state = imageState(chatId, messageId, 360)
    Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
        if (state is ImageState.Ready) {
            Image(state.bitmap.asImageBitmap(), contentDescription = "Matrica", modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun LocationText(message: Message, color: Color) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(message.until) {
        while (message.until > now) {
            delay(15_000)
            now = System.currentTimeMillis()
        }
    }
    val left = message.until - System.currentTimeMillis()
    val title = when {
        message.until == 0L -> "📍 Itt vagyok"
        left > 0 -> "📡 Élő helyzet · még ${(left / 60_000) + 1} perc"
        else -> "📍 Az élő megosztás véget ért"
    }
    Text(title, color = color, fontWeight = FontWeight.SemiBold)
    Text(
        if (left > 0) "Koppints a legfrissebb ponthoz" else "Koppints a térképhez",
        color = color, fontSize = 13.sp
    )
}

/** Videó: ha már le van töltve, az első képkockája látszik. */
@Composable
private fun VideoTile(message: Message) {
    val context = LocalContext.current
    val size = Repo.cachedSize(context, message.id)
    val frame by produceState<Bitmap?>(null, message.id, size) {
        value = if (size == 0L) null else withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(File(context.filesDir, "media/${message.id}").path)
                retriever.frameAtTime
            } catch (e: RuntimeException) {
                null
            } finally {
                retriever.release()
            }
        }
    }
    Box(
        Modifier.padding(6.dp).size(width = 220.dp, height = 150.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(Color(0xFF23232E)),
        contentAlignment = Alignment.Center
    ) {
        frame?.let {
            Image(
                it.asImageBitmap(),
                contentDescription = "Videó",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Text("▶", color = Color.White, fontSize = 40.sp)
        if (message.size > 0) {
            Text(
                sizeLabel(message.size),
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
            )
        }
    }
}

private val LINK = Regex("(https?://|www\\.)\\S+")

/** A szövegben lévő webcímek koppinthatók lesznek. */
private fun linked(source: String): AnnotatedString = buildAnnotatedString {
    val styled = parseFormat(source)
    val text = styled.text
    append(text)
    styled.spans.forEach { span ->
        val style = when (span.mark) {
            '*' -> SpanStyle(fontWeight = FontWeight.Bold)
            '_' -> SpanStyle(fontStyle = FontStyle.Italic)
            else -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        }
        addStyle(style, span.start, span.end)
    }
    // A telefonszám koppintásra hívható
    phoneNumbers(text).forEach { range ->
        addLink(
            LinkAnnotation.Url(
                "tel:" + text.substring(range).filter { it.isDigit() || it == '+' },
                TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))
            ),
            range.first,
            range.last + 1
        )
    }
    LINK.findAll(text).forEach { match ->
        val address = match.value.trimEnd('.', ',', ')', '!', '?')
        val url = if (address.startsWith("www.")) "https://$address" else address
        addLink(
            LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))),
            match.range.first,
            match.range.first + address.length
        )
    }
}

private sealed interface ImageState {
    data object Loading : ImageState
    data class Ready(val bitmap: Bitmap) : ImageState
    data class Failed(val message: String) : ImageState
}

@Composable
private fun imageState(chatId: String, messageId: String, maxSide: Int): ImageState {
    val context = LocalContext.current
    val state by produceState<ImageState>(ImageState.Loading, messageId) {
        value = try {
            ImageState.Ready(Images.load(Repo.loadMedia(context, chatId, messageId), maxSide))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ImageState.Failed("A kép most nem tölthető be.")
        }
    }
    return state
}

@Composable
private fun ChatImage(chatId: String, messageId: String) {
    when (val state = imageState(chatId, messageId, 800)) {
        ImageState.Loading -> Box(
            modifier = Modifier.size(220.dp),
            contentAlignment = Alignment.Center
        ) { CircularProgressIndicator() }

        is ImageState.Ready -> Image(
            bitmap = state.bitmap.asImageBitmap(),
            contentDescription = "Kép",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)
        )

        is ImageState.Failed -> Text(state.message, modifier = Modifier.padding(16.dp))
    }
}

@Composable
private fun VoiceRow(
    chatId: String,
    message: Message,
    player: VoicePlayer,
    isMine: Boolean,
    textColor: Color
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isPlaying = player.playingId == message.id
    val colors = MaterialTheme.colorScheme
    val color = if (isMine) onFill() else textColor
    Row(
        modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        IconButton(
            modifier = Modifier
                .size(44.dp)
                .background(if (isMine) onFill() else colors.primaryContainer, CircleShape),
            onClick = {
            scope.launch {
                try {
                    player.toggle(message.id, Repo.loadMedia(context, chatId, message.id))
                    val me = Repo.uid
                    if (!isMine && me != null && me !in message.heard) Repo.markHeard(chatId, message.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(
                        context, "A hangüzenet most nem játszható le.", Toast.LENGTH_LONG
                    ).show()
                }
            }
            }
        ) {
            Icon(
                if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                contentDescription = if (isPlaying) "Leállítás" else "Lejátszás",
                tint = if (isMine) fillColor() else colors.onPrimaryContainer
            )
        }
        // Díszítő hullámforma; minden üzenetnél ugyanaz marad
        Canvas(Modifier.size(width = 130.dp, height = 28.dp)) {
            val bars = 22
            val step = size.width / bars
            val seed = message.id.hashCode()
            repeat(bars) { index ->
                val level = 0.2f + 0.8f * (Math.floorMod(seed * 31 + index * index * 17 + index * 7, 11) / 10f)
                val x = step * index + step / 2
                val half = size.height * level / 2
                drawLine(
                    color,
                    Offset(x, size.height / 2 - half),
                    Offset(x, size.height / 2 + half),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        Text(durationLabel(message.durationMs), color = color, fontSize = 13.sp)
        if (isPlaying) {
            val speed = player.speed
            Text(
                if (speed == 1.5f) "1,5×" else "${speed.toInt()}×",
                color = color,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(color.copy(alpha = 0.18f))
                    .clickable { player.nextSpeed() }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
fun FullImage(chatId: String, messageId: String, onDismiss: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    // A sávok méretét a párbeszédablakon kívül kell kiolvasni, belül nem mindig jön meg
    val bars = WindowInsets.systemBars.asPaddingValues()
    val bottomSpace = bars.calculateTopPadding() + bars.calculateBottomPadding()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onDismiss() },
                        onDoubleTap = {
                            scale = if (scale > 1f) 1f else 2.5f
                            offset = Offset.Zero
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        offset = if (scale == 1f) Offset.Zero else offset + pan
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            when (val state = imageState(chatId, messageId, 1600)) {
                ImageState.Loading -> CircularProgressIndicator()
                is ImageState.Ready -> Image(
                    bitmap = state.bitmap.asImageBitmap(),
                    contentDescription = "Kép nagyban",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
                )
                is ImageState.Failed -> Text(state.message, color = Color.White)
            }
            val context = LocalContext.current
            Text(
                "💾 Mentés",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomSpace + 48.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC333333))
                    .clickable { saveImage(context, chatId, messageId) }
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActions(
    message: Message,
    me: String,
    names: Map<String, String>,
    onReact: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    isPinned: Boolean,
    onPin: () -> Unit,
    seen: List<String> = emptyList(),
    onSaveSticker: (() -> Unit)? = null,
    onSave: (() -> Unit)? = null,
    onSaveAlbum: (() -> Unit)? = null,
    onCopyImage: (() -> Unit)? = null,
    onWallpaper: (() -> Unit)? = null,
    onSelect: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onForward: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHighest)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                EMOJIS.forEach { emoji ->
                    val isChosen = message.reactions[me] == emoji
                    Text(
                        emoji,
                        fontSize = 28.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isChosen) colors.primaryContainer else Color.Transparent)
                            .clickable { onReact(emoji) }
                            .padding(6.dp)
                    )
                }
            }
            message.reactions.forEach { (uid, emoji) ->
                Text("$emoji  ${if (uid == me) "Te" else names[uid] ?: "Volt tag"}")
            }
            seen.forEach {
                Text("👁 $it", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
            if (onSaveSticker != null) MenuRow("Mentés a matricáim közé", onSaveSticker)
            if (onSave != null) MenuRow("💾 Mentés a telefonra", onSave)
            if (onSaveAlbum != null) MenuRow("🗂 Egész album mentése", onSaveAlbum)
            if (onCopyImage != null) MenuRow("Kép másolása", onCopyImage)
            if (onWallpaper != null) MenuRow("Beállítás háttérképnek", onWallpaper)
            if (onSelect != null) MenuRow("Több kijelölése", onSelect)
            MenuRow("Válasz", onReply)
            if (onShare != null) MenuRow("Megosztás más appba", onShare)
            MenuRow("Továbbítás", onForward)
            MenuRow(if (isPinned) "Kitűzés levétele" else "Kitűzés", onPin)
            if (message.sender == me && message.kind == Kind.TEXT) MenuRow("Szerkesztés", onEdit)
            if (message.kind == Kind.TEXT) {
                MenuRow("Szöveg másolása", onClick = {
                    clipboard.setText(AnnotatedString(message.text))
                    onDismiss()
                })
            }
            if (message.sender == me) MenuRow("Törlés mindenkinél", onDelete, colors.error)
        }
    }
}

@Composable
private fun MenuRow(label: String, onClick: () -> Unit, color: Color = Color.Unspecified) {
    Text(
        label,
        color = color,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp)
    )
}
