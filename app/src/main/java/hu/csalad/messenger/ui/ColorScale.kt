package hu.csalad.messenger.ui

import hu.csalad.messenger.data.theirStops
import hu.csalad.messenger.data.strongCode
import hu.csalad.messenger.data.softCode
import hu.csalad.messenger.data.SOFT_GRADIENTS
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.Switch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import hu.csalad.messenger.data.Options
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.csalad.messenger.data.BASE_COLORS
import hu.csalad.messenger.data.ColorChoice
import hu.csalad.messenger.data.DarkMode
import hu.csalad.messenger.data.GRADIENT_COLORS
import hu.csalad.messenger.data.Look
import hu.csalad.messenger.data.hslArgb

/** Alulról felcsúszó színskála a csevegés fejlécéből. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorSheet(chatId: String, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Színskála",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = onDismiss) { Text("Kész") }
            }
            TheirColorPicker(chatId)
            ChatColorPicker(chatId)
            Text("Az egész app színe", style = MaterialTheme.typography.titleMedium)
            ColorScale()
            Text("Csevegés háttere", style = MaterialTheme.typography.titleMedium)
            WallpaperPicker()
        }
    }
}

private val THEIR_COLORS = listOf(
    "Fehér" to 0xFFFFFFFF, "Rózsaszín" to 0xFFFFD9E6, "Barack" to 0xFFFFE0C7,
    "Vajsárga" to 0xFFFFF1B8, "Menta" to 0xFFCDEEDB, "Égkék" to 0xFFD2E8FF,
    "Levendula" to 0xFFE3D7FB, "Szürke" to 0xFFE1E3E8, "Korall" to 0xFFE8607A,
    "Zöld" to 0xFF2F8F66, "Kék" to 0xFF2F6FD0, "Sötét" to 0xFF2B2D3A
)

/** A bejövő üzenetek buborékjának színe, az egész appra vagy csak erre a csevegésre. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TheirColorPicker(chatId: String) {
    val context = LocalContext.current
    var onlyHere by remember { mutableStateOf(Options.hasOwnTheirs(chatId)) }
    val chosen = Options.theirs(chatId)
    val target = if (onlyHere) chatId else null
    Text("A bejövő üzenetek buborékja", style = MaterialTheme.typography.titleMedium)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Csak ennél a csevegésnél", Modifier.weight(1f))
        Switch(
            checked = onlyHere,
            onCheckedChange = {
                onlyHere = it
                if (!it) Options.setTheirs(context, chatId, null)
            }
        )
    }
    FilterChip(
        selected = chosen == null,
        // Egy csevegésnél a 0 jelzi, hogy itt az alap kell, akkor is, ha máshol színes
        onClick = { Options.setTheirs(context, target, if (onlyHere) 0L else null) },
        label = { Text("Alap") }
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        THEIR_COLORS.forEach { (name, color) ->
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(color))
                    .border(
                        if (chosen == color) 3.dp else 1.dp,
                        if (chosen == color) MaterialTheme.colorScheme.primary else Color.Gray,
                        CircleShape
                    )
                    .clickable { Options.setTheirs(context, target, color) }
                    .semantics { contentDescription = name }
            )
        }
    }
    Caption("Átmenetek")
    val gradients = SOFT_GRADIENTS.mapIndexed { index, (name, colors) ->
        Triple(name, softCode(index), colors)
    } + GRADIENT_COLORS.mapIndexed { index, choice ->
        Triple(choice.name, strongCode(index), theirStops(strongCode(index)))
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        gradients.forEach { (name, code, colors) ->
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(colors.map { Color(it) }))
                    .border(
                        if (chosen == code) 3.dp else 0.dp,
                        if (chosen == code) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                        CircleShape
                    )
                    .clickable { Options.setTheirs(context, target, code) }
                    .semantics { contentDescription = name }
            )
        }
    }
}

/** Saját buborékszín csak ennél a csevegésnél. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatColorPicker(chatId: String) {
    val context = LocalContext.current
    val chosen = Options.chatColor(chatId)
    Text("A te buborékod ennél a csevegésnél", style = MaterialTheme.typography.titleMedium)
    FilterChip(
        selected = chosen == null,
        onClick = { Options.setChatColor(context, chatId, null) },
        label = { Text("Az app színe") }
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        (BASE_COLORS.filterIndexed { index, _ -> index % 2 == 0 } + GRADIENT_COLORS).forEach { choice ->
            val isChosen = chosen != null && chosen.hue == choice.hue && chosen.sat == choice.sat &&
                chosen.lig == choice.lig && chosen.hue2 == choice.hue2
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(fillBrush(choice))
                    .border(
                        if (isChosen) 3.dp else 0.dp,
                        if (isChosen) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                        CircleShape
                    )
                    .clickable { Options.setChatColor(context, chatId, choice) }
                    .semantics { contentDescription = choice.name }
            )
        }
    }
}

/** Színcsempék, átmenetek, csúszkák és világos/sötét mód. */
@Composable
fun ColorScale() {
    val context = LocalContext.current
    val color = Look.color
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PremiumTile()
        Caption(if (Look.premium) "Alapszínek" else "Alapszínek · ${color.name}")
        Swatches(BASE_COLORS)
        Caption("Átmenetek")
        Swatches(GRADIENT_COLORS)

        fun track(steps: Int, at: (Float) -> Int) =
            Brush.horizontalGradient((0..steps).map { Color(at(it / steps.toFloat())) })

        HslSlider("Árnyalat", color.hue, 0f..360f, track(6) { hslArgb(it * 360f, 0.7f, 0.5f) }) {
            // Átmenetnél mindkét árnyalat együtt fordul, így az átmenet megmarad
            val second = color.hue2?.let { other -> (other + it - color.hue + 720f) % 360f }
            Look.preview(color.copy(hue = it, hue2 = second))
        }
        HslSlider("Telítettség", color.sat, 0.1f..1f, track(1) { hslArgb(color.hue, 0.1f + it * 0.9f, color.lig) }) {
            Look.preview(color.copy(sat = it))
        }
        HslSlider("Világosság", color.lig, 0.18f..0.55f, track(2) { hslArgb(color.hue, color.sat, 0.18f + it * 0.37f) }) {
            Look.preview(color.copy(lig = it))
        }

        Caption("Világos vagy sötét")
        val modes = listOf(DarkMode.LIGHT, DarkMode.DARK, DarkMode.BLACK, DarkMode.SYSTEM)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            modes.forEach { mode ->
                val isChosen = !Look.premium && Look.darkMode == mode
                val shape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(shape)
                        .background(
                            when (mode) {
                                DarkMode.LIGHT -> Color.White
                                DarkMode.DARK -> Color(0xFF10131A)
                                DarkMode.BLACK -> Color.Black
                                DarkMode.SYSTEM -> Color(0xFF5B6270)
                            }
                        )
                        .border(
                            if (isChosen) 3.dp else 1.dp,
                            if (isChosen) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                            shape
                        )
                        .semantics { selected = isChosen }
                        .clickable { Look.choose(context, mode) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (mode == DarkMode.SYSTEM) "Telefon" else mode.label,
                        color = if (mode == DarkMode.LIGHT) Color(0xFF161A22) else Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun PremiumTile() {
    val context = LocalContext.current
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF1B2744), Color(0xFFC79C52))))
            .border(
                3.dp,
                if (Look.premium) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                shape
            )
            .semantics { selected = Look.premium }
            .clickable { Look.choosePremium(context) },
        contentAlignment = Alignment.Center
    ) {
        Text("Prémium: Éjkék és arany", color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Caption(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun Swatches(colors: List<ColorChoice>) {
    val context = LocalContext.current
    colors.chunked(6).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { choice ->
                val isChosen = !Look.premium && Look.color == choice
                val shape = RoundedCornerShape(15.dp)
                Box(
                    Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(shape)
                        .background(fillBrush(choice))
                        .border(
                            3.dp,
                            if (isChosen) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                            shape
                        )
                        .semantics {
                            contentDescription = choice.name
                            selected = isChosen
                        }
                        .clickable { Look.choose(context, choice) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HslSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    track: Brush,
    onChange: (Float) -> Unit
) {
    val context = LocalContext.current
    Column {
        Caption(label)
        Slider(
            value = value.coerceIn(range),
            onValueChange = onChange,
            onValueChangeFinished = { Look.choose(context, Look.color) },
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.onSurface),
            track = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(track)
                )
            },
            modifier = Modifier.semantics { contentDescription = label }
        )
    }
}
