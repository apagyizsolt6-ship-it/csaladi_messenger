package hu.csalad.messenger.ui

import hu.csalad.messenger.data.Options
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import android.graphics.Bitmap
import android.graphics.Paint
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import hu.csalad.messenger.data.Images
import kotlinx.coroutines.CancellationException

private val PENS = listOf(
    "piros" to Color(0xFFFF4D4D), "sárga" to Color(0xFFFFD23F), "zöld" to Color(0xFF35B37E),
    "kék" to Color(0xFF3D8BFF), "fehér" to Color.White, "fekete" to Color.Black
)

/** A vonal vastagsága a kép szélességéhez képest. */
private const val PEN = 0.012f

private class Line(val color: Color, val points: List<Offset>)

/** Küldés előtt rá lehet rajzolni a képre és feliratot adni hozzá. */
@Composable
fun ImageEditor(uri: Uri, onDismiss: () -> Unit, onSend: (ByteArray) -> Unit) {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var original by remember(uri) { mutableStateOf<ByteArray?>(null) }
    val lines = remember(uri) { mutableStateListOf<Line>() }
    var current by remember(uri) { mutableStateOf<Line?>(null) }
    var color by remember { mutableStateOf(PENS.first().second) }
    var caption by remember(uri) { mutableStateOf("") }
    LaunchedEffect(uri) {
        try {
            val bytes = Images.compress(context, uri, Options.hdImages)
            original = bytes
            bitmap = Images.fromBytes(bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Toast.makeText(context, "A kép nem olvasható.", Toast.LENGTH_LONG).show()
            onDismiss()
        }
    }
    val light = ButtonDefaults.textButtonColors(contentColor = Color.White, disabledContentColor = Color.Gray)
    val bars = WindowInsets.systemBars.asPaddingValues()
    val bottomSpace = bars.calculateTopPadding() + bars.calculateBottomPadding()
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .safeDrawingPadding()
                .imePadding()
                .padding(12.dp)
                .padding(bottom = bottomSpace),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onDismiss, colors = light) { Text("Mégse") }
                TextButton(
                    enabled = lines.isNotEmpty(),
                    colors = light,
                    onClick = { lines.removeAt(lines.lastIndex) }
                ) {
                    Text("Visszavonás")
                }
                Button(
                    enabled = bitmap != null,
                    onClick = {
                        val source = bitmap ?: return@Button
                        val untouched = original
                        if (lines.isEmpty() && caption.isBlank() && untouched != null) {
                            onSend(untouched)
                        } else {
                            onSend(Images.fit(render(source, lines, caption.trim()), Options.hdImages))
                        }
                    }
                ) { Text("Küldés") }
            }
            // Felül van, hogy a billentyűzet ne takarja el, amit írsz
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it.take(60) },
                placeholder = { Text("Felirat a képre") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedPlaceholderColor = Color.LightGray,
                    unfocusedPlaceholderColor = Color.LightGray
                ),
                modifier = Modifier.fillMaxWidth()
            )
            val image = bitmap
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (image == null) {
                    CircularProgressIndicator()
                } else {
                    Box(Modifier.aspectRatio(image.width.toFloat() / image.height).clipToBounds()) {
                        Image(image.asImageBitmap(), "A küldendő kép", Modifier.fillMaxSize())
                        Canvas(
                            Modifier.fillMaxSize().pointerInput(uri) {
                                // A pontok 0 és 1 közé kerülnek, így a teljes méretű képen is stimmelnek
                                fun relative(at: Offset) =
                                    Offset(at.x / size.width, at.y / size.height)
                                detectDragGestures(
                                    onDragStart = { current = Line(color, listOf(relative(it))) },
                                    onDrag = { change, _ ->
                                        current = current?.let {
                                            Line(it.color, it.points + relative(change.position))
                                        }
                                    },
                                    onDragEnd = {
                                        current?.let(lines::add)
                                        current = null
                                    }
                                )
                            }
                        ) {
                            val stroke = Stroke(size.width * PEN, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            (lines + listOfNotNull(current)).forEach { line ->
                                val path = Path()
                                line.points.forEachIndexed { index, point ->
                                    val x = point.x * size.width
                                    val y = point.y * size.height
                                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                drawPath(path, line.color, style = stroke)
                            }
                            drawIntoCanvas {
                                drawCaption(it.nativeCanvas, size.width, size.height, caption.trim())
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                PENS.forEach { (name, pen) ->
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(pen)
                            .border(if (pen == color) 4.dp else 1.dp, Color.Gray, CircleShape)
                            .clickable { color = pen }
                            .semantics { contentDescription = "Toll színe: $name" }
                    )
                }
            }
        }
    }
}

private fun render(source: Bitmap, lines: List<Line>, caption: String): Bitmap {
    val result = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = android.graphics.Canvas(result)
    val width = result.width.toFloat()
    val height = result.height.toFloat()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width * PEN
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    lines.forEach { line ->
        val path = android.graphics.Path()
        line.points.forEachIndexed { index, point ->
            if (index == 0) path.moveTo(point.x * width, point.y * height)
            else path.lineTo(point.x * width, point.y * height)
        }
        paint.color = line.color.toArgb()
        canvas.drawPath(path, paint)
    }
    drawCaption(canvas, width, height, caption)
    return result
}

/** A felirat a kép alján, sötét sávon; az előnézet és a küldött kép is ezt használja. */
private fun drawCaption(canvas: android.graphics.Canvas, width: Float, height: Float, caption: String) {
    if (caption.isEmpty()) return
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = width * 0.065f
        isFakeBoldText = true
    }
    val wide = text.measureText(caption)
    if (wide > width * 0.94f) text.textSize *= width * 0.94f / wide
    val baseline = height - width * 0.06f
    val band = Paint().apply { color = 0x99000000.toInt() }
    val metrics = text.fontMetrics
    val pad = width * 0.02f
    canvas.drawRect(0f, baseline + metrics.ascent - pad, width, baseline + metrics.descent + pad, band)
    canvas.drawText(caption, width / 2f, baseline, text)
}
