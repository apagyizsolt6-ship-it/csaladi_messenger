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
    blend("Naplemente", 45, 315, 85, 43), blend("Óceán", 245, 170, 85, 39),
    blend("Erdő", 190, 75, 80, 29), blend("Galaxis", 290, 195, 80, 45),
    blend("Cukorka", 345, 245, 80, 47), blend("Parázs", 340, 45, 90, 41),
    blend("Sarkifény", 150, 280, 80, 37), blend("Málnaszörp", 355, 290, 80, 43),
    blend("Trópus", 175, 55, 85, 33), blend("Alkony", 265, 20, 75, 43),
    blend("Lagúna", 215, 140, 85, 36), blend("Levendula", 230, 320, 65, 49),
    blend("Tűz", 0, 55, 95, 40), blend("Mélytenger", 270, 190, 85, 33),
    blend("Tavasz", 110, 195, 75, 32), blend("Rubin", 325, 10, 85, 33),
    blend("Éjszaka", 225, 295, 70, 30), blend("Arany-bordó", 50, 340, 80, 34)
)

/** Átmenetnél az árnyalatok a rövidebb úton találkoznak középen. */
private fun middleHue(from: Float, to: Float): Float =
    (from + (((to - from + 540f) % 360f) - 180f) / 2f + 360f) % 360f

/** A kitöltés színei: átmenetnél sötétebbről világosabbra, három lépésben, hogy jól látsszon. */
fun gradientStops(choice: ColorChoice): List<Int> {
    val second = choice.hue2 ?: return listOf(readableFill(choice.hue, choice.sat, choice.lig))
    return listOf(
        readableFill(choice.hue, choice.sat, choice.lig * 0.7f),
        readableFill(middleHue(choice.hue, second), choice.sat, choice.lig),
        readableFill(second, choice.sat, min(0.62f, choice.lig * 1.35f))
    )
}

/** A bejövő buborék világos átmenetei (sötét betűvel). */
val SOFT_GRADIENTS: List<Pair<String, List<Long>>> = listOf(
    "Hajnal" to listOf(0xFFFFC6E0, 0xFFFFE9B0), "Hab" to listOf(0xFFBDE4FF, 0xFFE6D2FF),
    "Lime" to listOf(0xFFB8F2D0, 0xFFF2F7A8), "Őszibarack" to listOf(0xFFFFCBA8, 0xFFFFB8CF),
    "Jég" to listOf(0xFFA9EDF0, 0xFFC9D6FF), "Orgona" to listOf(0xFFD9C2FF, 0xFFFFC9E3)
)

private const val STRONG_FROM = 101

/** A bejövő buborék átmenetét negatív szám jelöli, hogy a sima színektől megkülönböztethető legyen. */
fun softCode(index: Int): Long = -(index + 1L)
fun strongCode(index: Int): Long = -(index + STRONG_FROM.toLong())

/** A bejövő buborék színe vagy színei a tárolt érték alapján. */
fun theirStops(code: Long): List<Long> {
    if (code >= 0) return listOf(code)
    val number = (-code).toInt()
    val strong = GRADIENT_COLORS.getOrNull(number - STRONG_FROM)
    if (strong != null) return gradientStops(strong).map { it.toLong() and 0xFFFFFFFFL }
    return SOFT_GRADIENTS.getOrNull(number - 1)?.second ?: listOf(0xFFE1E3E8)
}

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
