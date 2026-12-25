package hu.csalad.messenger.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Egy választható szín: árnyalat (0..360), telítettség és világosság (0..1); átmenetnél két árnyalat. */
data class ColorChoice(
    val name: String,
    val hue: Float,
    val sat: Float,
    val lig: Float,
    val hue2: Float? = null
)

private fun solid(name: String, h: Int, s: Int, l: Int) = ColorChoice(name, h.toFloat(), s / 100f, l / 100f)

private fun blend(name: String, a: Int, b: Int, s: Int, l: Int) =
    ColorChoice(name, a.toFloat(), s / 100f, l / 100f, b.toFloat())

val BASE_COLORS: List<ColorChoice> = listOf(
    solid("Piros", 0, 70, 45), solid("Korall", 12, 75, 46), solid("Narancs", 22, 85, 40),
    solid("Borostyán", 35, 90, 34), solid("Arany", 45, 85, 31), solid("Oliva", 68, 60, 28),
    solid("Lime", 90, 60, 29), solid("Zöld", 170, 77, 24), solid("Smaragd", 145, 75, 27),
    solid("Türkiz", 180, 75, 27), solid("Ciánkék", 192, 85, 31), solid("Égkék", 205, 85, 40),
    solid("Kék", 217, 75, 42), solid("Királykék", 230, 70, 50), solid("Indigó", 245, 60, 50),
    solid("Lila", 265, 55, 48), solid("Ibolya", 282, 55, 45), solid("Magenta", 305, 65, 40),
    solid("Rózsaszín", 330, 62, 44), solid("Málna", 345, 75, 42), solid("Bordó", 345, 65, 28),
    solid("Csokoládé", 22, 45, 30), solid("Ezüst", 215, 16, 40), solid("Grafit", 220, 20, 24)
)

val GRADIENT_COLORS: List<ColorChoice> = listOf(
    blend("Naplemente", 20, 330, 75, 42), blend("Óceán", 220, 180, 75, 36),
    blend("Erdő", 160, 95, 70, 27), blend("Galaxis", 260, 215, 65, 45),
    blend("Cukorka", 330, 270, 65, 45), blend("Parázs", 0, 35, 80, 40)
)

val DEFAULT_COLOR: ColorChoice = BASE_COLORS.first { it.name == "Zöld" }

/** A régi, hatféle szín neve -> a mostani megfelelője. */
fun oldAccentColor(old: String?): ColorChoice {
    val name = when (old) {
        "BLUE" -> "Kék"
        "PURPLE" -> "Lila"
        "RED" -> "Piros"
        "ORANGE" -> "Narancs"
        "PINK" -> "Rózsaszín"
        else -> "Zöld"
    }
    return BASE_COLORS.first { it.name == name }
}

fun colorName(choice: ColorChoice): String =
    (BASE_COLORS + GRADIENT_COLORS).firstOrNull { it.copy(name = choice.name) == choice }?.name ?: "Egyedi"

/** HSL -> 0xFFRRGGBB */
fun hslArgb(hue: Float, sat: Float, lig: Float): Int {
    val a = sat * min(lig, 1f - lig)
    fun channel(n: Int): Int {
        val k = (n + hue / 30f) % 12f
        val v = lig - a * max(-1f, min(min(k - 3f, 9f - k), 1f))
        return (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
    }
    return (0xFF shl 24) or (channel(0) shl 16) or (channel(8) shl 8) or channel(4)
}

/** Relatív fénysűrűség a kontraszt számításához. */
fun luminance(argb: Int): Double {
    fun linear(shift: Int): Double {
        val c = ((argb shr shift) and 0xFF) / 255.0
        return if (c <= 0.03928) c / 12.92 else ((abs(c) + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * linear(16) + 0.7152 * linear(8) + 0.0722 * linear(0)
}

/** Kitöltőszín, amin a fehér betű olvasható (legalább 4,5:1): a túl világosat sötétíti. */
fun readableFill(hue: Float, sat: Float, lig: Float): Int {
    var l = lig
    var color = hslArgb(hue, sat, l)
    while (luminance(color) > 0.183 && l > 0.05f) {
        l -= 0.01f
        color = hslArgb(hue, sat, l)
    }
    return color
}
