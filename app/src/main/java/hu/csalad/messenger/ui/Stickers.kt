package hu.csalad.messenger.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import hu.csalad.messenger.data.Images
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

private const val SIDE = 360

private class Family(val emoji: String, val label: String, val color: Long)

private val FAMILY = listOf(
    Family("🚗", "Úton vagyok!", 0xFF8C35B0),
    Family("❤️", "Puszi", 0xFFD6336C),
    Family("🍕", "Kaja van!", 0xFFE8743B),
    Family("😴", "Jó éjt!", 0xFF4A63C8),
    Family("🎂", "Boldog szülinapot!", 0xFFB0357F),
    Family("🏠", "Hazaértem", 0xFF2F9E62),
    Family("☕", "Kávé?", 0xFF8A6D1F),
    Family("📞", "Hívj fel!", 0xFF2F6FD0)
)

private fun png(bitmap: Bitmap): ByteArray =
    ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

/** A felirat az alsó sávba kerül, hosszú szövegnél kisebb betűvel. */
private fun drawLabel(canvas: Canvas, label: String, color: Int) {
    if (label.isBlank()) return
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 40f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val width = paint.measureText(label)
    if (width > SIDE - 60) paint.textSize *= (SIDE - 60) / width
    val half = paint.measureText(label) / 2 + 22
    val box = RectF(SIDE / 2f - half, SIDE - 72f, SIDE / 2f + half, SIDE - 8f)
    paint.color = -1
    canvas.drawRoundRect(RectF(box).apply { inset(-5f, -5f) }, 40f, 40f, paint)
    paint.color = color
    canvas.drawRoundRect(box, 34f, 34f, paint)
    paint.color = -1
    canvas.drawText(label, SIDE / 2f, box.centerY() - (paint.ascent() + paint.descent()) / 2, paint)
}

private fun familyBitmap(sticker: Family): Bitmap {
    val bitmap = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 220f
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText(sticker.emoji, SIDE / 2f, 240f, paint)
    drawLabel(canvas, sticker.label, sticker.color.toInt())
    return bitmap
}

private fun folder(context: Context) = File(context.filesDir, "matricak").apply { mkdirs() }

private fun ownStickers(context: Context) =
    folder(context).listFiles().orEmpty().sortedByDescending { it.name }

/** Egy kapott matrica a saját gyűjteménybe. */
fun saveSticker(context: Context, bytes: ByteArray) {
    File(folder(context), "${System.currentTimeMillis()}.png").writeBytes(bytes)
}

/** A fotóról levágja a hátteret; ha ez nem megy, kör alakúra vágja. */
private suspend fun cutOut(context: Context, uri: Uri): Pair<Bitmap, Boolean> {
    val source = Images.fromBytes(Images.compress(context, uri)) ?: error("A kép nem olvasható.")
    return try {
        val segmenter = SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
        )
        val result = segmenter.process(InputImage.fromBitmap(source, 0)).await()
        segmenter.close()
        (result.foregroundBitmap ?: error("Nincs alak a képen.")) to true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val side = minOf(source.width, source.height)
        val round = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(round)
        canvas.clipPath(android.graphics.Path().apply {
            addCircle(side / 2f, side / 2f, side / 2f, android.graphics.Path.Direction.CW)
        })
        canvas.drawBitmap(source, -(source.width - side) / 2f, -(source.height - side) / 2f, null)
        round to false
    }
}

private fun compose(subject: Bitmap, label: String): Bitmap {
    val bitmap = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val room = if (label.isBlank()) SIDE.toFloat() else SIDE - 50f
    val scale = minOf(SIDE / subject.width.toFloat(), room / subject.height)
    val w = subject.width * scale
    val h = subject.height * scale
    canvas.drawBitmap(
        subject, null, RectF((SIDE - w) / 2, room - h, (SIDE + w) / 2, room),
        Paint(Paint.FILTER_BITMAP_FLAG)
    )
    drawLabel(canvas, label, 0xFF8C35B0.toInt())
    return bitmap
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Cell(bitmap: Bitmap, modifier: Modifier, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .combinedClickable(onLongClick = onLongClick, onClick = onClick)
            .padding(4.dp)
    ) { Image(bitmap.asImageBitmap(), contentDescription = "Matrica", modifier = Modifier.fillMaxSize()) }
}

@Composable
fun StickerDialog(onSend: (ByteArray) -> Unit, onNew: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val family = remember { FAMILY.map { familyBitmap(it) } }
    val own = remember(version) {
        ownStickers(context).mapNotNull { file -> Images.fromBytes(file.readBytes())?.let { file to it } }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Matricák") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Családi", style = MaterialTheme.typography.titleSmall)
                family.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { Cell(it, Modifier.weight(1f), { onSend(png(it)) }) }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Text("Saját (hosszan nyomva törölhető)", style = MaterialTheme.typography.titleSmall)
                own.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (file, bitmap) ->
                            Cell(bitmap, Modifier.weight(1f), { onSend(file.readBytes()) }) {
                                file.delete()
                                version++
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                TextButton(onClick = onNew) { Text("＋ Új matrica fotóból") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Bezárás") } }
    )
}

/** Fotóválasztás, háttérlevágás, felirat, mentés. */
@Composable
fun StickerMaker(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var subject by remember { mutableStateOf<Bitmap?>(null) }
    var isWorking by remember { mutableStateOf(false) }
    var label by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isWorking = true
        scope.launch {
            try {
                val (cut, isCut) = cutOut(context, uri)
                subject = cut
                if (!isCut) {
                    Toast.makeText(
                        context, "A hátteret most nem sikerült levágni, kör alakú lesz.", Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, "A kép nem olvasható.", Toast.LENGTH_LONG).show()
            } finally {
                isWorking = false
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Új matrica") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val cut = subject
                if (isWorking) {
                    CircularProgressIndicator()
                } else if (cut != null) {
                    val preview = remember(cut, label) { compose(cut, label.trim()) }
                    Image(preview.asImageBitmap(), contentDescription = "Előnézet", modifier = Modifier.size(200.dp))
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it.take(24) },
                        label = { Text("Felirat (nem kötelező)") },
                        singleLine = true
                    )
                } else {
                    Text("Válassz egy fotót, amin jól látszik, akit ki akarsz vágni.", fontSize = 14.sp)
                }
                TextButton(enabled = !isWorking, onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Fotó választása") }
            }
        },
        confirmButton = {
            TextButton(enabled = subject != null && !isWorking, onClick = {
                val cut = subject ?: return@TextButton
                scope.launch {
                    withContext(Dispatchers.IO) { saveSticker(context, png(compose(cut, label.trim()))) }
                    onDone()
                }
            }) { Text("Mentés") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Mégse") } }
    )
}
