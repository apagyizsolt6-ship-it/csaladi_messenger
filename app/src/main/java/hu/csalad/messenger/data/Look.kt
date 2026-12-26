package hu.csalad.messenger.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class DarkMode(val label: String) {
    SYSTEM("Telefon szerint"), LIGHT("Világos"), DARK("Sötét"), BLACK("Fekete")
}

enum class Wallpaper(val label: String) {
    NONE("Sima"), TINT("Színes"), GRADIENT("Átmenet"), PARTNER("Profilkép"), PHOTO("Saját kép")
}

enum class TextSize(val label: String, val scale: Float) {
    TINY("Apró", 0.8f), SMALL("Kicsi", 0.9f), NORMAL("Közepes", 1f),
    LARGE("Nagy", 1.15f), HUGE("Óriás", 1.3f)
}

/** Mennyi hely legyen két üzenet között (egy üzenet alatt és fölött, dp-ben). */
enum class Spacing(val label: String, val padding: Int) {
    DENSE("Sűrű", 1), NORMAL("Közepes", 4), WIDE("Tágas", 7), WIDEST("Nagyon tágas", 11)
}

/** A buborék sarkai: nagy sarok és a küldő felőli „csőr”. */
enum class BubbleShape(val label: String, val corner: Int, val tail: Int) {
    CLASSIC("Alap", 18, 5), ROUND("Kerek", 24, 24), SOFT("Lágy", 12, 12),
    SQUARE("Szögletes", 4, 4), SPEECH("Beszédbuborék", 18, 0)
}

/** A telefonon eleve meglévő betűtípusok; letölteni nem kell őket. */
enum class AppFont(val label: String, val family: String?) {
    DEFAULT("Alap", null), SANS("Sima", "sans-serif"), LIGHT("Vékony", "sans-serif-light"),
    THIN("Hajszálvékony", "sans-serif-thin"), MEDIUM("Vastagabb", "sans-serif-medium"),
    BLACK("Nagyon vastag", "sans-serif-black"), CONDENSED("Keskeny", "sans-serif-condensed"),
    SMALLCAPS("Kiskapitális", "sans-serif-smallcaps"), SERIF("Talpas", "serif"),
    MONO("Írógép", "monospace"), SERIF_MONO("Régi írógép", "serif-monospace"),
    CASUAL("Laza kézírás", "casual"), CURSIVE("Folyóírás", "cursive")
}

/** A kinézet beállításai; csak ezen a telefonon érvényesek. */
object Look {
    private const val PREFS = "kinezet"

    var color by mutableStateOf(DEFAULT_COLOR)
        private set
    /** Az „Éjkék és arany” prémium kinézet; egy másik szín választása kikapcsolja. */
    var premium by mutableStateOf(true)
        private set
    var darkMode by mutableStateOf(DarkMode.SYSTEM)
        private set
    var wallpaper by mutableStateOf(Wallpaper.NONE)
        private set

    var textSize by mutableStateOf(TextSize.NORMAL)
        private set

    var spacing by mutableStateOf(Spacing.NORMAL)
        private set

    var bubble by mutableStateOf(BubbleShape.CLASSIC)
        private set
    var font by mutableStateOf(AppFont.DEFAULT)
        private set

    /** A saját háttérkép, ha van kiválasztva. */
    var photo by mutableStateOf<Bitmap?>(null)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun photoFile(context: Context) = File(context.filesDir, "hatter.jpg")

    fun load(context: Context) {
        val prefs = prefs(context)
        color = if (prefs.contains("hue")) {
            val saved = ColorChoice(
                "",
                prefs.getFloat("hue", DEFAULT_COLOR.hue),
                prefs.getFloat("sat", DEFAULT_COLOR.sat),
                prefs.getFloat("lig", DEFAULT_COLOR.lig),
                prefs.getFloat("hue2", -1f).takeIf { it >= 0f }
            )
            saved.copy(name = colorName(saved))
        } else {
            oldAccentColor(prefs.getString("accent", null))
        }
        premium = prefs.getBoolean("premium", true)
        darkMode = DarkMode.entries.firstOrNull { it.name == prefs.getString("dark", null) }
            ?: DarkMode.SYSTEM
        wallpaper = Wallpaper.entries.firstOrNull { it.name == prefs.getString("wallpaper", null) }
            ?: Wallpaper.NONE
        textSize = TextSize.entries.firstOrNull { it.name == prefs.getString("text", null) }
            ?: TextSize.NORMAL
        spacing = Spacing.entries.firstOrNull { it.name == prefs.getString("spacing", null) }
            ?: Spacing.NORMAL
        bubble = BubbleShape.entries.firstOrNull { it.name == prefs.getString("bubble", null) }
            ?: BubbleShape.CLASSIC
        font = AppFont.entries.firstOrNull { it.name == prefs.getString("font", null) }
            ?: AppFont.DEFAULT
    }

    fun choose(context: Context, value: BubbleShape) {
        bubble = value
        prefs(context).edit().putString("bubble", value.name).apply()
    }

    fun choose(context: Context, value: AppFont) {
        font = value
        prefs(context).edit().putString("font", value.name).apply()
    }

    fun choose(context: Context, value: Spacing) {
        spacing = value
        prefs(context).edit().putString("spacing", value.name).apply()
    }

    fun choose(context: Context, value: TextSize) {
        textSize = value
        prefs(context).edit().putString("text", value.name).apply()
    }

    /** Csúsztatás közben csak a képernyő frissül. */
    fun preview(value: ColorChoice) {
        premium = false
        color = value.copy(name = colorName(value))
    }

    fun choose(context: Context, value: ColorChoice) {
        preview(value)
        prefs(context).edit()
            .putFloat("hue", value.hue)
            .putFloat("sat", value.sat)
            .putFloat("lig", value.lig)
            .putFloat("hue2", value.hue2 ?: -1f)
            .putBoolean("premium", false)
            .apply()
    }

    fun choosePremium(context: Context) {
        premium = true
        prefs(context).edit().putBoolean("premium", true).apply()
    }

    fun choose(context: Context, value: DarkMode) {
        // A prémium kinézet sötét; világos vagy fekete módhoz a választott szín lép a helyére
        premium = false
        darkMode = value
        prefs(context).edit().putString("dark", value.name).putBoolean("premium", false).apply()
    }

    fun choose(context: Context, value: Wallpaper) {
        wallpaper = value
        prefs(context).edit().putString("wallpaper", value.name).apply()
    }

    suspend fun setPhoto(context: Context, uri: Uri) {
        val bytes = Images.compress(context, uri)
        withContext(Dispatchers.IO) { photoFile(context).writeBytes(bytes) }
        photo = Images.fromBytes(bytes)
        choose(context, Wallpaper.PHOTO)
    }

    suspend fun loadPhoto(context: Context) {
        val file = photoFile(context)
        if (photo == null && file.exists()) photo = Images.load(file, 1600)
    }
}
