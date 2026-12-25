package hu.csalad.messenger.ui

import android.graphics.Bitmap
import android.widget.Toast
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    seenText: String?,
    player: VoicePlayer,
    onLongPress: () -> Unit,
    onOpenImage: () -> Unit,
    quoted: Message? = null,
    quotedName: String = "",
    onQuoteClick: () -> Unit = {},
    isHighlighted: Boolean = false
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val background = if (isMine) colors.primaryContainer else colors.surfaceContainerHigh
    val foreground = if (isMine) colors.onPrimaryContainer else colors.onSurface

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        if (senderName != null) {
            Text(
                senderName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 2.dp)
            )
        }
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(background)
                .border(
                    2.dp,
                    if (isHighlighted) colors.primary else Color.Transparent,
                    RoundedCornerShape(18.dp)
                )
                .combinedClickable(
                    onClick = {
                        when (message.kind) {
                            Kind.IMAGE -> onOpenImage()
                            Kind.LOCATION -> {
                                val lat = message.lat
                                val lng = message.lng
                                if (lat != null && lng != null) openMap(context, lat, lng)
                            }
                        }
                    },
                    onLongClick = { if (message.kind != Kind.DELETED) onLongPress() }
                )
        ) {
            val inset = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp)
            if (message.replyTo != null && message.kind != Kind.DELETED) {
                Column(
                    modifier = Modifier
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface.copy(alpha = 0.6f))
                        .clickable(onClick = onQuoteClick)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    if (quoted != null) {
                        Text(
                            quotedName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary
                        )
                    }
                    Text(
                        quoted?.let { previewText(it.kind, it.text) } ?: "Korábbi üzenet",
                        color = colors.onSurfaceVariant,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            when (message.kind) {
                Kind.TEXT -> Text(message.text, color = foreground, modifier = inset)
                Kind.IMAGE -> ChatImage(chatId, message.id)
                Kind.AUDIO -> VoiceRow(chatId, message, player, foreground)
                Kind.LOCATION -> Column(modifier = inset) {
                    Text("📍 Itt vagyok", color = foreground, fontWeight = FontWeight.SemiBold)
                    Text("Koppints a térképhez", color = foreground, fontSize = 13.sp)
                }
                Kind.DELETED -> Text(
                    "Törölt üzenet",
                    color = colors.onSurfaceVariant,
                    fontStyle = FontStyle.Italic,
                    modifier = inset
                )
                else -> Text(
                    "Ezt az üzenetet csak az app újabb verziója tudja megmutatni.",
                    color = foreground,
                    modifier = inset
                )
            }
            Text(
                (if (message.isEdited && message.kind == Kind.TEXT) "szerkesztve · " else "") +
                    timeLabel(message.createdAt) + when {
                    !isMine -> ""
                    message.isPending -> " · küldés…"
                    else -> " ✓"
                },
                fontSize = 11.sp,
                color = foreground.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 6.dp)
            )
        }
        if (message.reactions.isNotEmpty()) {
            Text(
                reactionCounts(message.reactions)
                    .joinToString("  ") { (emoji, count) -> if (count > 1) "$emoji $count" else emoji },
                fontSize = 14.sp,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceVariant)
                    .clickable(onClick = onLongPress)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        if (seenText != null) {
            Text(
                seenText,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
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
private fun VoiceRow(chatId: String, message: Message, player: VoicePlayer, color: Color) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isPlaying = player.playingId == message.id
    Row(
        modifier = Modifier.padding(start = 4.dp, end = 16.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = {
            scope.launch {
                try {
                    player.toggle(message.id, Repo.loadMedia(context, chatId, message.id))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(
                        context, "A hangüzenet most nem játszható le.", Toast.LENGTH_LONG
                    ).show()
                }
            }
        }) {
            Icon(
                if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                contentDescription = if (isPlaying) "Leállítás" else "Lejátszás",
                tint = color
            )
        }
        Text("Hangüzenet · ${durationLabel(message.durationMs)}", color = color)
    }
}

@Composable
fun FullImage(chatId: String, messageId: String, onDismiss: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onDismiss)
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
        }
    }
}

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
    onPin: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Bezárás") } },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    EMOJIS.forEach { emoji ->
                        val isChosen = message.reactions[me] == emoji
                        Text(
                            emoji,
                            fontSize = 24.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isChosen) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                                .clickable { onReact(emoji) }
                                .padding(6.dp)
                        )
                    }
                }
                message.reactions.forEach { (uid, emoji) ->
                    Text("$emoji  ${if (uid == me) "Te" else names[uid] ?: "Volt tag"}")
                }
                TextButton(onClick = onReply) { Text("Válasz") }
                TextButton(onClick = onPin) { Text(if (isPinned) "Kitűzés levétele" else "Kitűzés") }
                if (message.sender == me && message.kind == Kind.TEXT) {
                    TextButton(onClick = onEdit) { Text("Szerkesztés") }
                }
                if (message.kind == Kind.TEXT) {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(message.text))
                        onDismiss()
                    }) { Text("Szöveg másolása") }
                }
                if (message.sender == me) {
                    TextButton(onClick = onDelete) {
                        Text("Törlés mindenkinél", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    )
}
