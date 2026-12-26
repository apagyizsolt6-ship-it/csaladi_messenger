package hu.csalad.messenger.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.util.Log
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import hu.csalad.messenger.MainActivity
import hu.csalad.messenger.data.Chat
import hu.csalad.messenger.data.Repo
import kotlinx.coroutines.CancellationException
import java.io.File

/**
 * A kezdőképernyős parancsikon és rajta az olvasatlan üzenetek száma.
 * A parancsikonra az Android nem tesz számot, ezért a képébe rajzoljuk.
 */
object HomeBadge {
    private const val SHORTCUT = "csalad"

    private fun prefs(context: Context) = context.getSharedPreferences("ikon", Context.MODE_PRIVATE)
    private fun file(context: Context) = File(context.filesDir, "ikon.png")

    fun shortcut(context: Context, icon: Bitmap): ShortcutInfoCompat =
        ShortcutInfoCompat.Builder(context, SHORTCUT)
            .setShortLabel("Család")
            .setIcon(shortcutIcon(icon, prefs(context).getInt("szam", 0)))
            .setIntent(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW))
            .build()

    /**
     * Szám nélkül rendes (a telefon formájára vágott) ikon. Olvasatlan üzenetnél átlátszó
     * peremű kép, mert a rendes ikonból a telefon levágná a sarokból kilógó számot.
     */
    private fun shortcutIcon(icon: Bitmap, count: Int): IconCompat =
        if (count <= 0) IconCompat.createWithAdaptiveBitmap(icon)
        else IconCompat.createWithBitmap(cornerBadge(icon, count))

    fun isPinned(context: Context): Boolean = ShortcutManagerCompat
        .getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED)
        .any { it.id == SHORTCUT }

    /** A szám nélküli képet eltárolja, hogy később rá lehessen rajzolni. */
    fun remember(context: Context, icon: Bitmap) {
        file(context).outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Az olvasatlanok összege alapján frissíti a parancsikont. */
    suspend fun refresh(context: Context, me: String, chats: List<Chat>) {
        val pinned = isPinned(context)
        if (!pinned && FamilyWidget.ids(context).isEmpty()) return
        var total = 0
        for (chat in chats) {
            if (!chat.isUnreadFor(me) || Notifier.visibleChat == chat.id) continue
            total += try {
                Repo.countSince(chat.id, chat.readAt[me] ?: 0).coerceAtLeast(1)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("HomeBadge", "Az üzenetek most nem számolhatók meg", e)
                1
            }
        }
        prefs(context).edit().putInt("szam", total).apply()
        FamilyWidget.draw(context)
        val icon = stored(context) ?: return
        if (pinned) ShortcutManagerCompat.updateShortcuts(context, listOf(shortcut(context, icon)))
    }

    private fun stored(context: Context): Bitmap? = BitmapFactory.decodeFile(file(context).path)

    /**
     * A widget képe: a látható rész lekerekítve, körülötte átlátszó perem, hogy a szám
     * a jobb felső sarokból kicsit kilóghasson. Null, ha még nincs ikon.
     */
    fun widgetIcon(context: Context): Bitmap? {
        val full = stored(context) ?: return null
        return cornerBadge(full, prefs(context).getInt("szam", 0))
    }

    /** A kép látható része lekerekítve, a szám a jobb felső sarokból kissé kilógva. */
    private fun cornerBadge(full: Bitmap, count: Int): Bitmap {
        val side = full.width * 2 / 3
        val edge = (full.width - side) / 2
        val margin = side / 10f
        val box = side + (margin * 2).toInt()
        val result = Bitmap.createBitmap(box, box, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = BitmapShader(full, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setTranslate(margin - edge, margin - edge) })
        }
        val corner = side * 0.24f
        canvas.drawRoundRect(margin, margin, margin + side, margin + side, corner, corner, paint)
        if (count > 0) {
            drawBadge(canvas, margin + side * 0.93f, margin + side * 0.07f, side * 0.17f, count)
        }
        return result
    }

    private fun drawBadge(canvas: Canvas, x: Float, y: Float, r: Float, count: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(x, y, r, paint)
        paint.color = 0xFFE5322D.toInt()
        canvas.drawCircle(x, y, r * 0.88f, paint)
        paint.color = 0xFFFFFFFF.toInt()
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        val label = if (count > 99) "99+" else count.toString()
        paint.textSize = r * if (label.length > 2) 0.8f else 1.15f
        canvas.drawText(label, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }
}
