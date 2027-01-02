package hu.csalad.messenger.ui

import android.content.Context
import android.media.AudioManager
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.csalad.messenger.data.KeyboardStyle
import hu.csalad.messenger.data.Keys
import hu.csalad.messenger.data.Options
import hu.csalad.messenger.data.Typed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A billentyűsor gombjai, amelyek az app funkcióit nyitják. */
class KeyboardActions(
    val send: () -> Unit,
    val sticker: () -> Unit,
    val photo: () -> Unit,
    val voice: () -> Unit,
    val dictate: () -> Unit,
    val nudge: (() -> Unit)?,
    val close: () -> Unit,
    val toSystem: () -> Unit
)

private class KeyColors(
    val back: Brush, val key: Color, val special: Color, val text: Color,
    val accent: Color, val onAccent: Color
)

@Composable
private fun keyColors(): KeyColors = if (Options.keyboard == KeyboardStyle.GALAXY) {
    KeyColors(
        Brush.linearGradient(listOf(Color(0xFF6A1FC9), Color(0xFF3B4FD0), Color(0xFF128CAA))),
        Color.White.copy(alpha = .18f), Color.Black.copy(alpha = .22f), Color.White,
        Color.White, Color(0xFF5B2BC4)
    )
} else {
    val scheme = MaterialTheme.colorScheme
    KeyColors(
        SolidColor(scheme.surfaceContainerHigh), scheme.surface, scheme.primaryContainer,
        scheme.onSurface, scheme.primary, scheme.onPrimary
    )
}

private val EMOJI_PANEL = ("😀 😃 😄 😁 😆 😅 🤣 😂 🙂 😉 😊 😇 🥰 😍 🤩 😘 😗 😚 😋 😜 🤪 😎 🤗 🤔 " +
    "🤭 🤫 😏 😒 🙄 😬 😴 🤒 🤢 🥵 🥶 😱 😭 😢 😡 🤬 🥳 🥺 👍 👎 👌 ✌️ 🤞 👏 🙌 🙏 💪 👋 🫣 " +
    "❤️ 🧡 💛 💚 💙 💜 💔 💕 🔥 ✨ 🎉 🎂 🎁 🌹 ☕ 🍕 🍞 🥛 🏠 🚗 🏫 ⚽ 🐶 🐱 ☀️ 🌧️ ❄️ ⏰ 📞 ✅ ❌").split(" ")

@Composable
fun ChatKeyboard(typed: Typed, onTyped: (Typed) -> Unit, actions: KeyboardActions) {
    val context = LocalContext.current
    val view = LocalView.current
    val colors = keyColors()
    val size = Options.keySize
    val height = size.height.dp
    val current by rememberUpdatedState(typed)
    val change by rememberUpdatedState(onTyped)
    var shift by remember { mutableStateOf<Boolean?>(null) }
    var isLocked by remember { mutableStateOf(false) }
    var shiftTapped by remember { mutableLongStateOf(0L) }
    var alternatives by remember { mutableStateOf("") }
    var isEmoji by remember { mutableStateOf(false) }
    val upper = Options.onlyCapitals || isLocked ||
        (shift ?: (Options.capitalize && Keys.startsSentence(typed)))

    fun feedback() {
        if (Options.keyVibrate) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (Options.keySound) {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audio.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 0.6f)
        }
    }

    fun put(piece: String) {
        alternatives = ""
        shift = null
        change(Keys.insert(current, piece))
    }

    fun cased(letter: String) = if (upper) letter.uppercase() else letter

    Column(
        modifier = Modifier.fillMaxWidth().background(colors.back).padding(horizontal = 3.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Felső sor: ékezetek, szóajánlás vagy a saját gyors mondatok
        val suggestions = Keys.suggest(typed, Options.wordCounts)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when {
                alternatives.isNotEmpty() -> alternatives.forEach { sign ->
                    Pill(cased(sign.toString()), colors, height, 52.dp) { feedback(); put(cased(sign.toString())) }
                }
                suggestions.isNotEmpty() -> suggestions.forEach { word ->
                    val shown = if (Options.onlyCapitals || isLocked) word.uppercase() else word
                    Pill(shown, colors, 34.dp, 96.dp) { feedback(); change(Keys.complete(current, shown)) }
                }
                else -> Options.quickReplies.forEach { phrase ->
                    val shown = if (Options.onlyCapitals || isLocked) phrase.uppercase() else phrase
                    Pill(shown, colors, 34.dp, 64.dp) { feedback(); put(shown) }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Pill("▼", colors, 34.dp, 40.dp, actions.close)
            Pill("🏷 Matrica", colors, 34.dp, 40.dp, actions.sticker)
            Pill("📷", colors, 34.dp, 44.dp, actions.photo)
            Pill("🎤 Hang", colors, 34.dp, 40.dp, actions.voice)
            Pill("🗣 Diktálás", colors, 34.dp, 40.dp, actions.dictate)
            actions.nudge?.let { Pill("👋 Bökés", colors, 34.dp, 40.dp, it) }
            Pill("🎨", colors, 34.dp, 44.dp) {
                Options.setKeyboard(
                    context,
                    if (Options.keyboard == KeyboardStyle.GALAXY) KeyboardStyle.CLEAN else KeyboardStyle.GALAXY
                )
            }
            Pill("⌨️", colors, 34.dp, 44.dp, actions.toSystem)
            Options.recentEmojis.forEach { emoji ->
                Pill(emoji, colors, 34.dp, 40.dp) { feedback(); put(emoji) }
            }
        }

        if (isEmoji) {
            Column(
                modifier = Modifier.fillMaxWidth().height(height * 5 + 20.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                EMOJI_PANEL.chunked(8).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        line.forEach { emoji ->
                            KeyBox(emoji, Color.Transparent, colors.text, height, 24, {
                                feedback()
                                Options.usedEmoji(context, emoji)
                                put(emoji)
                            })
                        }
                        repeat(8 - line.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
        } else {
            Keys.ROWS.forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    line.forEach { sign ->
                        val letter = sign.toString()
                        KeyBox(
                            cased(letter), colors.key, colors.text, height, size.font,
                            onTap = { feedback(); put(cased(letter)) },
                            onHold = Keys.ALTERNATIVES[letter]?.let { others ->
                                { feedback(); alternatives = others }
                            }
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            KeyBox(
                if (isLocked || Options.onlyCapitals) "ABC🔒" else "⇧",
                if (upper) colors.accent else colors.special,
                if (upper) colors.onAccent else colors.text, height,
                if (isLocked || Options.onlyCapitals) 13 else size.font,
                weight = 1.4f,
                onTap = {
                    feedback()
                    val now = System.currentTimeMillis()
                    // Dupla koppintás: csupa nagybetű, amíg újra meg nem nyomod
                    if (isLocked) {
                        isLocked = false
                        shift = false
                    } else if (now - shiftTapped < 800) {
                        isLocked = true
                    } else {
                        shift = !upper
                    }
                    shiftTapped = now
                }
            )
            KeyBox(
                if (isEmoji) "abc" else "😊", colors.special, colors.text, height, size.font,
                weight = 1.2f, onTap = { feedback(); isEmoji = !isEmoji }
            )
            SpaceKey(
                colors, height,
                onSpace = {
                    feedback()
                    alternatives = ""
                    shift = null
                    change(Keys.space(current, true))
                },
                onMove = { steps -> change(Keys.move(current, steps)) }
            )
            DeleteKey(
                colors, height, size.font,
                onOne = { feedback(); shift = null; change(Keys.backspace(current)) },
                onWord = { feedback(); shift = null; change(Keys.deleteWord(current)) }
            )
            KeyBox(
                "➤", colors.accent, colors.onAccent, height, size.font, weight = 1.6f,
                onTap = { feedback(); shift = null; actions.send() },
                onHold = { feedback(); put("\n") }
            )
        }
    }
}

@Composable
private fun Pill(label: String, colors: KeyColors, height: Dp, minWidth: Dp, onTap: () -> Unit) {
    val tap by rememberUpdatedState(onTap)
    Box(
        modifier = Modifier
            .height(height)
            .widthIn(min = minWidth)
            .clip(RoundedCornerShape(50))
            .background(colors.key)
            // Görgethető sorban a koppintás nem indulhat el húzás közben
            .pointerInput(Unit) { detectTapGestures(onTap = { tap() }) }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun RowScope.KeyBox(
    label: String,
    back: Color,
    ink: Color,
    height: Dp,
    font: Int,
    onTap: () -> Unit,
    onHold: (() -> Unit)? = null,
    weight: Float = 1f
) {
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    Box(
        modifier = Modifier
            .weight(weight)
            .height(height)
            .clip(RoundedCornerShape(9.dp))
            .background(back)
            .pointerInput(onHold == null) {
                detectTapGestures(
                    onTap = { tap() },
                    onLongPress = if (onHold == null) null else ({ hold?.invoke() })
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = ink, fontSize = font.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Clip
        )
    }
}

/** Koppintva szóköz, oldalra húzva a kurzort viszi. */
@Composable
private fun RowScope.SpaceKey(colors: KeyColors, height: Dp, onSpace: () -> Unit, onMove: (Int) -> Unit) {
    val space by rememberUpdatedState(onSpace)
    val move by rememberUpdatedState(onMove)
    Box(
        modifier = Modifier
            .weight(4f)
            .height(height)
            .clip(RoundedCornerShape(9.dp))
            .background(colors.key)
            .pointerInput(Unit) { detectTapGestures(onTap = { space() }) }
            .pointerInput(Unit) {
                var dragged = 0f
                val step = 12.dp.toPx()
                detectHorizontalDragGestures(onDragStart = { dragged = 0f }) { input, amount ->
                    input.consume()
                    dragged += amount
                    val steps = (dragged / step).toInt()
                    if (steps != 0) {
                        dragged -= steps * step
                        move(steps)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text("‹ magyar ›", color = colors.text, fontSize = 13.sp)
    }
}

/** Koppintva egy jelet töröl, lenyomva tartva egész szavakat. */
@Composable
private fun RowScope.DeleteKey(colors: KeyColors, height: Dp, font: Int, onOne: () -> Unit, onWord: () -> Unit) {
    val one by rememberUpdatedState(onOne)
    val word by rememberUpdatedState(onWord)
    val scope = rememberCoroutineScope()
    Box(
        modifier = Modifier
            .weight(1.4f)
            .height(height)
            .clip(RoundedCornerShape(9.dp))
            .background(colors.special)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    var repeated = false
                    val job = scope.launch {
                        delay(450)
                        while (true) {
                            repeated = true
                            word()
                            delay(220)
                        }
                    }
                    val released = tryAwaitRelease()
                    job.cancel()
                    if (released && !repeated) one()
                })
            },
        contentAlignment = Alignment.Center
    ) {
        Text("⌫", color = colors.text, fontSize = font.sp)
    }
}
