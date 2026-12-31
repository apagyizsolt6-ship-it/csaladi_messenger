package hu.csalad.messenger.ui

import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.outlined.Person
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.csalad.messenger.data.Options
import hu.csalad.messenger.data.Images
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Look
import androidx.compose.ui.text.font.FontFamily
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.Repo
import kotlinx.coroutines.CancellationException

/** Lebegő fejléc: név, állapot, hívás, videó és színskála; kereséskor beviteli mező. */
@Composable
fun ChatHeader(
    title: String,
    status: String?,
    isTyping: Boolean,
    partner: Member?,
    isOnline: Boolean,
    search: String?,
    onSearch: (String) -> Unit,
    onBack: () -> Unit,
    onCall: ((Boolean) -> Unit)?,
    onColors: () -> Unit,
    onProfile: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 3.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Vissza")
            }
            if (search != null) {
                TextField(
                    value = search,
                    onValueChange = onSearch,
                    placeholder = { Text("Keresés az üzenetekben") },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    ),
                    modifier = Modifier.weight(1f)
                )
            } else {
                Box(
                    contentAlignment = Alignment.BottomEnd,
                    modifier = Modifier.clickable(enabled = partner != null, onClick = onProfile)
                ) {
                    if (partner != null) {
                        Avatar(partner.name, memberColor(partner.uid), 40.dp, partner.photo)
                    } else {
                        Avatar(title, fillColor(), 40.dp)
                    }
                    if (isOnline) {
                        Box(
                            Modifier
                                .size(14.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                                .padding(2.dp)
                                .background(Color(0xFF2EBD59), CircleShape)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                        .clickable(enabled = partner != null, onClick = onProfile)
                ) {
                    Text(
                        title,
                        fontSize = 17.sp,
                        fontFamily = if (Look.premium) FontFamily.Serif else null,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (status != null) {
                        Text(
                            status,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isTyping) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (onCall != null) {
                    RoundButton(Icons.Outlined.Call, "Hanghívás", isFilled = false, size = 40) { onCall(false) }
                    RoundButton(Icons.Outlined.Videocam, "Videóhívás", isFilled = false, size = 40) { onCall(true) }
                }
                RoundButton(Icons.Outlined.Palette, "Színskála", isFilled = true, size = 40, onClick = onColors)
            }
        }
    }
}

/** Kerek gomb a választott színnel kitöltve vagy halványan. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RoundButton(
    icon: ImageVector,
    label: String,
    isFilled: Boolean,
    enabled: Boolean = true,
    size: Int = 48,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(
                if (isFilled) fillBrush() else SolidColor(MaterialTheme.colorScheme.primaryContainer)
            )
            .combinedClickable(enabled = enabled, onLongClick = onLongClick, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (isFilled) onFill() else MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** A fejléc alatti chipek: kitűzött üzenet, képek, keresés. */
@Composable
fun ChatChips(
    pinned: String?,
    morePinned: Int,
    onPinned: () -> Unit,
    onImages: () -> Unit,
    onSearch: () -> Unit,
    onDate: () -> Unit,
    onNudge: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (pinned != null) {
            val more = if (morePinned > 0) "  +$morePinned" else ""
            val short = if (pinned.length > 28) pinned.take(28) + "…" else pinned
            Chip("📌 $short$more", isStrong = true, onClick = onPinned)
        }
        if (onNudge != null) Chip("👋 Bökés", isStrong = true, onClick = onNudge)
        Chip("Képek", onClick = onImages)
        Chip("Keresés", onClick = onSearch)
        Chip("Dátum", onClick = onDate)
    }
}

@Composable
private fun Chip(text: String, isStrong: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (isStrong) colors.primaryContainer else colors.surfaceContainer,
        contentColor = if (isStrong) colors.onPrimaryContainer else colors.onSurface
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun QuickReplies(onSend: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 10.dp, end = 10.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Options.quickReplies.forEach { reply -> Chip(reply, isStrong = true) { onSend(reply) } }
    }
}

/** A „+” gomb csempéi. */
@Composable
fun AttachTiles(
    onQuickReply: ((String) -> Unit)?,
    onGallery: () -> Unit,
    onCamera: () -> Unit,
    onLocation: () -> Unit,
    onFile: () -> Unit,
    onScan: () -> Unit,
    onVideo: () -> Unit,
    onContact: () -> Unit,
    onSticker: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 3.dp
    ) {
        Column {
            if (onQuickReply != null) QuickReplies(onQuickReply)
            Row(
                modifier = Modifier.padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Tile("Galéria", Icons.Outlined.Image, Modifier.weight(1f), onGallery)
                Tile("Kamera", Icons.Outlined.PhotoCamera, Modifier.weight(1f), onCamera)
                Tile("Hol vagyok", Icons.Outlined.LocationOn, Modifier.weight(1f), onLocation)
            }
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Tile("Fájl", Icons.Outlined.Description, Modifier.weight(1f), onFile)
                Tile("Szkenner", Icons.Outlined.DocumentScanner, Modifier.weight(1f), onScan)
                Tile("Névjegy", Icons.Outlined.Person, Modifier.weight(1f), onContact)
            }
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Tile("Videó felvétel", Icons.Outlined.Videocam, Modifier.weight(1f), onVideo)
                Tile("Matrica", Icons.Outlined.EmojiEmotions, Modifier.weight(1f), onSticker)
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Tile(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
    ) {
        val color = MaterialTheme.colorScheme.onPrimaryContainer
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
        Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

/** A csevegés képei rácsban. */
@Composable
fun ChatImages(chatId: String, onOpen: (Message) -> Unit, onDismiss: () -> Unit) {
    val images by produceState<List<Message>?>(null, chatId) {
        value = try {
            Repo.recentMessages(chatId, 1000).filter { it.kind == Kind.IMAGE && !it.isSticker }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Bezárás") } },
        title = { Text("Képek") },
        text = {
            val found = images
            when {
                found == null -> CircularProgressIndicator()
                found.isEmpty() -> Text("Még nincs elküldött kép.")
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.heightIn(max = 420.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(found, key = { it.id }) { message ->
                        Thumbnail(chatId, message.id) { onOpen(message) }
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Thumbnail(
    chatId: String,
    messageId: String,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, messageId) {
        value = try {
            Images.load(Repo.loadMedia(context, chatId, messageId), 300)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onLongClick = onLongClick, onClick = onClick)
    ) {
        bitmap?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "Kép",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** Három hullámzó pont, amíg a másik ír; a családi csevegésben a nevével. */
@Composable
fun TypingBubble(names: String?) {
    val wave = rememberInfiniteTransition(label = "gépel")
    Row(
        modifier = Modifier
            .padding(start = 12.dp, bottom = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics { contentDescription = "${names ?: ""} éppen ír" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (names != null) {
            Text(names, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        repeat(3) { index ->
            val alpha by wave.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    tween(450),
                    RepeatMode.Reverse,
                    StartOffset(index * 150)
                ),
                label = "pont"
            )
            Box(
                Modifier
                    .size(7.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = alpha), CircleShape)
            )
        }
    }
}

/** Hová menjen a továbbított üzenet. */
@Composable
fun ForwardDialog(targets: List<Pair<String, String>>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Mégse") } },
        title = { Text("Továbbítás") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                targets.forEach { (chatId, name) ->
                    Text(
                        name,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(chatId) }
                            .padding(vertical = 14.dp)
                    )
                }
            }
        }
    )
}
