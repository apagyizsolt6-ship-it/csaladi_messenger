package hu.csalad.messenger.ui

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutManagerCompat
import hu.csalad.messenger.data.ICON_MAX_HEADS
import hu.csalad.messenger.data.IconStyle
import hu.csalad.messenger.data.Images
import hu.csalad.messenger.data.Member
import hu.csalad.messenger.data.Repo
import hu.csalad.messenger.data.Spot
import hu.csalad.messenger.data.iconSpots
import hu.csalad.messenger.service.FamilyWidget
import hu.csalad.messenger.service.HomeBadge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Az adaptív ikon mérete; a telefon a középső kétharmadot mutatja. */
private const val FULL = 432
private const val VISIBLE = 288

/** Parancsikon a kezdőképernyőre a család profilképeiből. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeIconSettings(members: List<Member>, familyOrder: List<String>, isOwner: Boolean) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ikon", Context.MODE_PRIVATE) }
    var style by remember {
        mutableStateOf(
            IconStyle.entries.firstOrNull { it.name == prefs.getString("minta", null) }
                ?: IconStyle.BUBBLE
        )
    }
    var order by remember {
        mutableStateOf(prefs.getString("sorrend", "").orEmpty().split(",").filter { it.isNotEmpty() })
    }
    // A saját koppintásaid az elsők; ha nincs ilyen, a családi alapsorrend érvényes
    val effective = order.ifEmpty { familyOrder }
    val sorted = members.sortedBy { member ->
        effective.indexOf(member.uid).let { if (it < 0) Int.MAX_VALUE else it }
    }
    val photos = remember(members) {
        members.associate { it.uid to it.photo?.let(Images::fromBytes) }
    }
    var background by remember { mutableStateOf(prefs.getInt("alapszin", WHITE)) }
    val icons = remember(sorted, photos, background) {
        IconStyle.entries.associateWith { drawIcon(it, sorted, photos, background) }
    }

    @Composable
    fun Preview(icon: Bitmap, label: String, size: Dp, modifier: Modifier = Modifier) {
        val edge = (FULL - VISIBLE) / 2
        val shown = remember(icon) { Bitmap.createBitmap(icon, edge, edge, VISIBLE, VISIBLE) }
        Image(
            shown.asImageBitmap(),
            contentDescription = label,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(22.dp))
                // Fehér alapnál is látsszon az ikon széle a világos háttéren
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
        )
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 3
    ) {
        IconStyle.entries.forEach { option ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .border(
                        2.dp,
                        if (option == style) MaterialTheme.colorScheme.primary
                        else Color.Transparent,
                        RoundedCornerShape(24.dp)
                    )
                    .clickable(onClickLabel = "Kiválasztás") {
                        style = option
                        prefs.edit().putString("minta", option.name).apply()
                    }
                    .padding(6.dp)
            ) {
                Preview(icons.getValue(option), option.label, 72.dp)
                Text(option.label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    Text("Az ikon alapszíne", style = MaterialTheme.typography.titleMedium)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ICON_COLORS.forEach { (name, color) ->
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(color))
                    .border(
                        if (background == color) 3.dp else 1.dp,
                        if (background == color) MaterialTheme.colorScheme.primary else Color.Gray,
                        CircleShape
                    )
                    .clickable {
                        background = color
                        prefs.edit().putInt("alapszin", color).apply()
                        // A kint lévő ikon és widget azonnal átszíneződik
                        applyIcon(context, drawIcon(style, sorted, photos, color), members)
                    }
                    .semantics { contentDescription = name }
            )
        }
    }
    Text(
        "Koppints egy névre, hogy előre kerüljön. A „Szülők” mintán az első kettő a nagy fej.",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        sorted.forEachIndexed { index, member ->
            FilterChip(
                selected = index < ICON_MAX_HEADS,
                onClick = {
                    order = listOf(member.uid) + sorted.map { it.uid }.filter { it != member.uid }
                    prefs.edit().putString("sorrend", order.joinToString(",")).apply()
                },
                label = { Text("${index + 1}. ${member.name}") }
            )
        }
    }
    if (isOwner) {
        val scope = rememberCoroutineScope()
        val uids = sorted.map { it.uid }
        OutlinedButton(
            enabled = uids != familyOrder,
            onClick = {
                scope.launch {
                    val message = try {
                        Repo.setIconOrder(uids)
                        "Mostantól ez mindenkinél az alapsorrend."
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Repo.describe(e)
                    }
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
        ) { Text("Legyen ez a sorrend mindenkinek az alap") }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Preview(icons.getValue(style), "Így fog kinézni", 120.dp)
    }
    Button(
        enabled = members.isNotEmpty(),
        onClick = { putOnHomeScreen(context, icons.getValue(style)) },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Kitétel a kezdőképernyőre") }
    Button(
        enabled = members.isNotEmpty(),
        onClick = { putWidget(context, icons.getValue(style)) },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Widget kitétele (számmal)") }
    Text(
        "Ha a gomb után semmi nem történik: nyomj hosszan a kezdőképernyő üres részére, " +
            "Widgetek → Családi Messenger → Család.",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
        "Ha a profilképek változnak, nyomd meg újra a gombot. Ha nem jelenik meg az ikon, " +
            "engedélyezd a parancsikonokat az app rendszerbeállításaiban.",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** Csak a már kint lévő ikont és widgetet cseréli, újat nem tesz ki. */
private fun applyIcon(context: Context, icon: Bitmap, members: List<Member>) {
    if (members.isEmpty()) return
    val pinned = HomeBadge.isPinned(context)
    if (!pinned && FamilyWidget.ids(context).isEmpty()) return
    HomeBadge.remember(context, icon)
    FamilyWidget.draw(context)
    if (pinned) {
        ShortcutManagerCompat.updateShortcuts(context, listOf(HomeBadge.shortcut(context, icon)))
    }
}

/** Az ikont elmenti, a kint lévő widgetet frissíti, ha még nincs, kitenni próbálja. */
private fun putWidget(context: Context, icon: Bitmap) {
    HomeBadge.remember(context, icon)
    if (FamilyWidget.ids(context).isNotEmpty()) {
        FamilyWidget.draw(context)
        Toast.makeText(context, "A widget frissítve", Toast.LENGTH_LONG).show()
        return
    }
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported ||
        !manager.requestPinAppWidget(FamilyWidget.component(context), null, null)
    ) {
        Toast.makeText(context, "Tedd ki kézzel a Widgetek listájából.", Toast.LENGTH_LONG).show()
    }
}

/** Ha már kint van, csak a képét cseréli. */
private fun putOnHomeScreen(context: Context, icon: Bitmap) {
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    HomeBadge.remember(context, icon)
    val shortcut = HomeBadge.shortcut(context, icon)
    val isPinned = HomeBadge.isPinned(context)
    when {
        isPinned -> {
            ShortcutManagerCompat.updateShortcuts(context, listOf(shortcut))
            toast("Az ikon frissítve")
        }
        !ShortcutManagerCompat.isRequestPinShortcutSupported(context) ||
            !ShortcutManagerCompat.requestPinShortcut(context, shortcut, null) ->
            toast("Ez a kezdőképernyő nem enged parancsikont.")
    }
}

private const val WHITE = 0xFFFFFFFF.toInt()
private const val NAVY = 0xFF17213C.toInt()
private val ICON_COLORS = listOf(
    "Fehér" to WHITE,
    "Sötétkék" to NAVY,
    "Fekete" to 0xFF111111.toInt(),
    "Lila" to 0xFF6A4FC4.toInt(),
    "Kék" to 0xFF1E6FD9.toInt(),
    "Türkiz" to 0xFF12908E.toInt(),
    "Zöld" to 0xFF2E7D32.toInt(),
    "Sárga" to 0xFFFFD54F.toInt(),
    "Narancs" to 0xFFF57C00.toInt(),
    "Piros" to 0xFFC62828.toInt(),
    "Rózsaszín" to 0xFFF48FB1.toInt(),
    "Világoskék" to 0xFFBBDEFB.toInt()
)
private const val NAVY_LIGHT = 0xFF243258.toInt()
private const val NAVY_DARK = 0xFF090D18.toInt()
private const val GOLD_LIGHT = 0xFFF0D9A4.toInt()
private const val GOLD_DARK = 0xFFC79C52.toInt()
private const val GOLD = 0xFFE3C282.toInt()
private const val INK = 0xFF1A1406.toInt()

private fun drawIcon(
    style: IconStyle,
    members: List<Member>,
    photos: Map<String, Bitmap?>,
    background: Int
): Bitmap {
    val bitmap = Bitmap.createBitmap(FULL, FULL, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    fun gradient(from: Int, to: Int, size: Float) =
        LinearGradient(0f, 0f, size, size, from, to, Shader.TileMode.CLAMP)

    // A sötétkék a régi, átmenetes alap; a többi egyszínű
    paint.color = background
    if (background == NAVY) paint.shader = gradient(NAVY_LIGHT, NAVY_DARK, FULL.toFloat())
    canvas.drawRect(0f, 0f, FULL.toFloat(), FULL.toFloat(), paint)

    // Innen 100×100-as egységekben rajzol a látható rész közepére
    val edge = (FULL - VISIBLE) / 2f
    canvas.translate(edge, edge)
    canvas.scale(VISIBLE / 100f, VISIBLE / 100f)

    paint.shader = gradient(GOLD_LIGHT, GOLD_DARK, 100f)
    when (style) {
        IconStyle.BUBBLE -> canvas.drawPath(bubblePath(), paint)
        IconStyle.HOUSE -> canvas.drawPath(housePath(), paint)
        IconStyle.HEART -> canvas.drawPath(heartPath(), paint)
        IconStyle.CIRCLE -> {
            canvas.drawCircle(50f, 50f, 10f, paint)
            paint.shader = null
            paint.color = INK
            canvas.save()
            canvas.translate(50f, 50f)
            canvas.scale(0.17f, 0.17f)
            canvas.translate(-50f, -51f)
            canvas.drawPath(heartPath(), paint)
            canvas.restore()
        }
        IconStyle.MOSAIC, IconStyle.FAMILY -> Unit
    }
    paint.shader = null

    val onGold = style == IconStyle.BUBBLE || style == IconStyle.HOUSE || style == IconStyle.HEART
    iconSpots(style, members.size).forEachIndexed { index, spot ->
        val member = members[index]
        drawHead(canvas, paint, spot, member, photos[member.uid], if (onGold) INK else GOLD)
    }
    return bitmap
}

private fun drawHead(
    canvas: Canvas,
    paint: Paint,
    spot: Spot,
    member: Member,
    photo: Bitmap?,
    ring: Int
) {
    val box = RectF(spot.x - spot.r, spot.y - spot.r, spot.x + spot.r, spot.y + spot.r)
    canvas.save()
    canvas.clipPath(Path().apply { addCircle(spot.x, spot.y, spot.r, Path.Direction.CW) })
    if (photo != null) {
        // Középről négyzetre vágva
        val side = minOf(photo.width, photo.height)
        val left = (photo.width - side) / 2
        val top = (photo.height - side) / 2
        paint.color = -1
        canvas.drawBitmap(photo, Rect(left, top, left + side, top + side), box, paint)
    } else {
        paint.color = memberColor(member.uid).toArgb()
        canvas.drawRect(box, paint)
        paint.color = -1
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = spot.r
        val letter = member.name.trim().take(1).uppercase().ifEmpty { "?" }
        canvas.drawText(letter, spot.x, spot.y - (paint.ascent() + paint.descent()) / 2, paint)
    }
    canvas.restore()
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 2f
    paint.color = ring
    canvas.drawCircle(spot.x, spot.y, spot.r, paint)
    paint.style = Paint.Style.FILL
}

private fun bubblePath() = Path().apply {
    moveTo(50f, 12f)
    cubicTo(74f, 12f, 90f, 27f, 90f, 48f)
    cubicTo(90f, 69f, 74f, 84f, 50f, 84f)
    cubicTo(44f, 84f, 38f, 83f, 33f, 81f)
    lineTo(17f, 89f)
    lineTo(21f, 73f)
    cubicTo(14f, 66f, 10f, 58f, 10f, 48f)
    cubicTo(10f, 27f, 26f, 12f, 50f, 12f)
    close()
}

private fun housePath() = Path().apply {
    moveTo(50f, 9f)
    lineTo(93f, 46f)
    lineTo(83f, 46f)
    lineTo(83f, 86f)
    lineTo(17f, 86f)
    lineTo(17f, 46f)
    lineTo(7f, 46f)
    close()
}

private fun heartPath() = Path().apply {
    moveTo(50f, 91f)
    cubicTo(16f, 68f, 6f, 50f, 9f, 34f)
    cubicTo(13f, 12f, 40f, 9f, 50f, 27f)
    cubicTo(60f, 9f, 87f, 12f, 91f, 34f)
    cubicTo(94f, 50f, 84f, 68f, 50f, 91f)
    close()
}
