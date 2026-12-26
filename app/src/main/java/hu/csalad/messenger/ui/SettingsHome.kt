package hu.csalad.messenger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.csalad.messenger.data.Options
import hu.csalad.messenger.data.SettingsStyle

enum class SettingsGroup(val chip: String, val title: String) {
    LOOK("Kinézet", "KINÉZET"),
    ALERT("Értesítés", "ÉRTESÍTÉS ÉS BIZTONSÁG"),
    DATA("Adatok", "ADATOK"),
    ACCOUNT("Fiók", "FIÓK ÉS CSALÁD")
}

/** Egy beállításcsoport: csempe vagy sor a főoldalon, koppintásra saját oldala nyílik. */
class SettingsEntry(
    val title: String,
    val summary: String,
    val emoji: String,
    color: Long,
    val group: SettingsGroup,
    val content: @Composable ColumnScope.() -> Unit
) {
    val color = Color(color)
}

private val GLASS = listOf(Color(0xFF4A1FA8), Color(0xFFA3308F), Color(0xFFD96A3F))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsHome(
    entries: List<SettingsEntry>,
    myName: String,
    myPhoto: ByteArray?,
    myColor: Color,
    familySize: Int,
    onBack: () -> Unit
) {
    var openTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableIntStateOf(-1) }
    val open = entries.firstOrNull { it.title == openTitle }
    BackHandler(enabled = open != null) { openTitle = null }
    val style = Options.settingsStyle
    val isGlass = open == null && style == SettingsStyle.GLASS
    val mainScroll = rememberScrollState()

    Box(
        Modifier
            .fillMaxSize()
            .background(
                if (isGlass) Brush.verticalGradient(GLASS)
                else Brush.verticalGradient(
                    listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background)
                )
            )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = if (isGlass) Color.White else MaterialTheme.colorScheme.onBackground,
            topBar = {
                val ink = if (isGlass) Color.White else MaterialTheme.colorScheme.onBackground
                TopAppBar(
                    title = { Text(open?.title ?: "Beállítások", fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = ink,
                        navigationIconContentColor = ink
                    ),
                    navigationIcon = {
                        IconButton(onClick = { if (open == null) onBack() else openTitle = null }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Vissza")
                        }
                    }
                )
            }
        ) { padding ->
            val scroll = if (open == null) mainScroll else key(open.title) { rememberScrollState() }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(scroll)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (open != null) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            content = open.content
                        )
                    }
                } else {
                    val profile = entries.first()
                    val openEntry = { entry: SettingsEntry -> openTitle = entry.title }
                    val shown = entries.filter { filter < 0 || it.group.ordinal == filter }
                    when (style) {
                        SettingsStyle.TILES -> {
                            ProfileCard(myName, myPhoto, myColor, familySize) { openEntry(profile) }
                            Tiles(entries.drop(1), openEntry)
                        }
                        SettingsStyle.CARDS -> {
                            Filters(filter) { filter = it }
                            Groups(shown) { title, items ->
                                GroupTitle(title)
                                Rows(items, openEntry)
                            }
                        }
                        SettingsStyle.MIXED -> {
                            ProfileCard(myName, myPhoto, myColor, familySize) { openEntry(profile) }
                            Filters(filter) { filter = it }
                            Groups(shown.filter { it !== profile }) { title, items ->
                                GroupTitle(title)
                                Tiles(items, openEntry)
                            }
                        }
                        SettingsStyle.GLASS -> Glass(entries, openEntry)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Groups(
    entries: List<SettingsEntry>,
    group: @Composable (String, List<SettingsEntry>) -> Unit
) {
    SettingsGroup.entries.forEach { g ->
        val items = entries.filter { it.group == g }
        if (items.isNotEmpty()) group(g.title, items)
    }
}

@Composable
private fun GroupTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp)
    )
}

@Composable
private fun Filters(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = selected < 0,
            onClick = { onSelect(-1) },
            label = { Text("Mind") },
            shape = CircleShape
        )
        SettingsGroup.entries.forEach {
            FilterChip(
                selected = selected == it.ordinal,
                onClick = { onSelect(it.ordinal) },
                label = { Text(it.chip) },
                shape = CircleShape
            )
        }
    }
}

@Composable
private fun ProfileCard(
    name: String,
    photo: ByteArray?,
    color: Color,
    familySize: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF5B2BC4), Color(0xFFC0398F))))
            .clickable(onClickLabel = "Profil", onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Avatar(name, color, 58.dp, photo)
        Column(Modifier.weight(1f)) {
            Text(name, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text("Család · $familySize tag", color = Color.White.copy(alpha = 0.85f))
        }
        Text("✏️", fontSize = 20.sp)
    }
}

@Composable
private fun Badge(entry: SettingsEntry, size: Int) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size / 3).dp))
            .background(entry.color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) { Text(entry.emoji, fontSize = (size / 2).sp) }
}

@Composable
private fun Tiles(entries: List<SettingsEntry>, onOpen: (SettingsEntry) -> Unit) {
    entries.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { entry ->
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { onOpen(entry) }
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Badge(entry, 40)
                        Text(
                            entry.title,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            entry.summary,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            minLines = 2,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Rows(entries: List<SettingsEntry>, onOpen: (SettingsEntry) -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            entries.forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(entry) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Badge(entry, 38)
                    Column(Modifier.weight(1f)) {
                        Text(entry.title, fontWeight = FontWeight.Bold)
                        Text(
                            entry.summary,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("›", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun Modifier.glass(onClick: () -> Unit) = this
    .clip(RoundedCornerShape(24.dp))
    .background(Color.White.copy(alpha = 0.16f))
    .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(24.dp))
    .clickable(onClick = onClick)

@Composable
private fun GlassTile(entry: SettingsEntry, modifier: Modifier, onOpen: (SettingsEntry) -> Unit) {
    Column(
        modifier.glass { onOpen(entry) }.padding(14.dp),
        verticalArrangement = Arrangement.Bottom
    ) {
        Text(entry.emoji, fontSize = 30.sp)
        Spacer(Modifier.height(6.dp))
        Text(entry.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2)
    }
}

/** Különböző méretű „üveg” csempék, alattuk a ritkábban használtak chipként. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Glass(entries: List<SettingsEntry>, onOpen: (SettingsEntry) -> Unit) {
    fun find(title: String) = entries.first { it.title == title }
    val look = find("Kinézet")
    val alerts = find("Értesítések és hívás")
    val lock = find("Biztonság")
    val storage = find("Tárhely")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassTile(look, Modifier.weight(1f).height(242.dp), onOpen)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassTile(alerts, Modifier.fillMaxWidth().height(115.dp), onOpen)
            GlassTile(lock, Modifier.fillMaxWidth().height(115.dp), onOpen)
        }
    }
    GlassTile(storage, Modifier.fillMaxWidth(), onOpen)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        entries.filter { it !== look && it !== alerts && it !== lock && it !== storage }.forEach {
            Text(
                "${it.emoji} ${it.title}",
                fontWeight = FontWeight.Bold,
                modifier = Modifier.glass { onOpen(it) }.padding(horizontal = 14.dp, vertical = 12.dp)
            )
        }
    }
}

/** A beállítások főoldalának stílusa. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsStylePicker() {
    val context = LocalContext.current
    Text("A beállítások stílusa", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsStyle.entries.forEach {
            FilterChip(
                selected = Options.settingsStyle == it,
                onClick = { Options.setSettingsStyle(context, it) },
                label = { Text(it.label) },
                shape = CircleShape
            )
        }
    }
}
