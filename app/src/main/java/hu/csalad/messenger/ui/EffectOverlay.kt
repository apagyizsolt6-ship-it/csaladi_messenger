package hu.csalad.messenger.ui

import android.content.Context
import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import hu.csalad.messenger.data.Effect
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.effectFor
import kotlin.math.sin
import kotlin.random.Random

private const val FRESH = 10 * 60_000L

/** A legújabb üzenethez tartozó animáció, üzenetenként egyszer. Az érintést nem fogja el. */
@Composable
fun EffectOverlay(chatId: String, newest: Message?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var playing by remember(chatId) { mutableStateOf<Effect?>(null) }
    val progress = remember(chatId) { Animatable(0f) }
    LaunchedEffect(newest?.id) {
        val message = newest ?: return@LaunchedEffect
        if (message.kind != Kind.TEXT) return@LaunchedEffect
        if (System.currentTimeMillis() - message.createdAt > FRESH) return@LaunchedEffect
        val effect = effectFor(message.text) ?: return@LaunchedEffect
        val played = context.getSharedPreferences("effektek", Context.MODE_PRIVATE)
        if (played.getString(chatId, null) == message.id) return@LaunchedEffect
        played.edit().putString(chatId, message.id).apply()
        playing = effect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(3_500, easing = LinearEasing))
        playing = null
    }
    val effect = playing ?: return
    Canvas(modifier) {
        val random = Random(effect.ordinal + 7)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        val t = progress.value
        drawIntoCanvas { canvas ->
            repeat(40) { index ->
                val x = random.nextFloat() * size.width + sin((t * 8 + index).toDouble()).toFloat() * 18f
                val speed = 1.1f + random.nextFloat()
                val start = random.nextFloat() * 0.6f
                // A szívek felfelé szállnak, a konfetti és a hó hullik
                val travelled = (t * speed * 1.4f - start) * size.height
                val y = if (effect == Effect.HEARTS) size.height - travelled else travelled
                paint.textSize = (18 + random.nextInt(18)).sp.toPx()
                paint.alpha = ((1f - t) * 4f).coerceIn(0f, 1f).times(255).toInt()
                canvas.nativeCanvas.drawText(effect.symbols[index % effect.symbols.size], x, y, paint)
            }
        }
    }
}
