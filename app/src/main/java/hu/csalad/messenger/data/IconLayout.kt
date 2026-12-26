package hu.csalad.messenger.data

import kotlin.math.cos
import kotlin.math.sin

enum class IconStyle(val label: String) {
    CIRCLE("Körben"), MOSAIC("Mozaik"), BUBBLE("Buborék"),
    FAMILY("Szülők"), HOUSE("Ház"), HEART("Szív")
}

/** Egy fej helye és sugara a 100×100-as ikonon. */
data class Spot(val x: Float, val y: Float, val r: Float)

const val ICON_MAX_HEADS = 6

/** Hová kerülnek a fejek az adott mintán; legfeljebb [ICON_MAX_HEADS] fér el. */
fun iconSpots(style: IconStyle, members: Int): List<Spot> {
    val n = members.coerceIn(0, ICON_MAX_HEADS)
    if (n == 0) return emptyList()
    val many = n > 4
    return when (style) {
        IconStyle.CIRCLE -> {
            val ring = if (many) 31f else 27f
            val r = if (many) 13.5f else 17f
            List(n) {
                val angle = Math.toRadians(-90.0 + it * 360.0 / n)
                Spot(50f + ring * cos(angle).toFloat(), 50f + ring * sin(angle).toFloat(), r)
            }
        }
        IconStyle.MOSAIC -> when (n) {
            1 -> listOf(Spot(50f, 50f, 34f))
            2 -> grid(n, 50f, 46f, 0f, 22f)
            else -> if (many) grid(n, 50f, 29f, 31f, 14f) else grid(n, 50f, 42f, 42f, 20f)
        }
        IconStyle.BUBBLE -> when {
            many -> grid(n, 48.5f, 23f, 26f, 11f)
            n < 3 -> grid(n, 48f, 36f, 0f, 17f)
            else -> grid(n, 48.5f, 30f, 29f, 14f)
        }
        IconStyle.HOUSE ->
            if (many) grid(n, 63f, 21f, 22f, 10f) else grid(n, 62f, 30f, 24f, 13.5f)
        IconStyle.FAMILY -> when {
            n == 1 -> listOf(Spot(50f, 50f, 32f))
            n == 2 -> listOf(Spot(31f, 50f, 21f), Spot(69f, 50f, 21f))
            else -> {
                val parents = listOf(Spot(31f, 38f, 20f), Spot(69f, 38f, 20f))
                val xs = when (n - 2) {
                    1 -> listOf(50f)
                    2 -> listOf(37f, 63f)
                    3 -> listOf(27f, 50f, 73f)
                    else -> listOf(23f, 41f, 59f, 77f)
                }
                val r = if (n <= 4) 15f else if (n == 5) 11.5f else 9.5f
                parents + xs.map { Spot(it, 70f, r) }
            }
        }
        IconStyle.HEART -> when {
            n == 1 -> listOf(Spot(50f, 45f, 22f))
            !many -> listOf(Spot(31f, 36f, 15f), Spot(69f, 36f, 15f)) +
                if (n == 3) listOf(Spot(50f, 62f, 13f))
                else listOf(Spot(38f, 62f, 12f), Spot(62f, 62f, 12f)).take(n - 2)
            else -> listOf(
                Spot(27f, 34f, 11f), Spot(50f, 42f, 11f), Spot(73f, 34f, 11f),
                Spot(36f, 60f, 10f), Spot(64f, 60f, 10f), Spot(50f, 74f, 9f)
            ).take(n)
        }
    }
}

/** Legfeljebb két sor, soronként középre igazítva. */
private fun grid(n: Int, cy: Float, dx: Float, dy: Float, r: Float): List<Spot> {
    val rows = when (n) {
        1 -> listOf(1)
        2 -> listOf(2)
        else -> listOf((n + 1) / 2, n / 2)
    }
    return rows.flatMapIndexed { row, count ->
        val y = cy + (row - (rows.size - 1) / 2f) * dy
        List(count) { Spot(50f + (it - (count - 1) / 2f) * dx, y, r) }
    }
}
