package hu.csalad.messenger

import hu.csalad.messenger.data.SOFT_GRADIENTS
import hu.csalad.messenger.data.strongCode
import hu.csalad.messenger.data.softCode
import hu.csalad.messenger.data.theirStops
import hu.csalad.messenger.data.gradientStops
import hu.csalad.messenger.data.BASE_COLORS
import hu.csalad.messenger.data.GRADIENT_COLORS
import hu.csalad.messenger.data.colorName
import hu.csalad.messenger.data.hslArgb
import hu.csalad.messenger.data.luminance
import hu.csalad.messenger.data.oldAccentColor
import hu.csalad.messenger.data.readableFill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorsTest {
    @Test
    fun hslConversion() {
        assertEquals(0xFFFF0000.toInt(), hslArgb(0f, 1f, 0.5f))
        assertEquals(0xFF0000FF.toInt(), hslArgb(240f, 1f, 0.5f))
    }

    @Test
    fun whiteTextStaysReadableOnEveryFill() {
        for (hue in 0..360 step 5) {
            val fill = readableFill(hue.toFloat(), 1f, 0.55f)
            assertTrue("hue $hue", 1.05 / (luminance(fill) + 0.05) >= 4.5)
        }
    }

    @Test
    fun namesAndOldSettings() {
        assertEquals(24, BASE_COLORS.size)
        assertEquals(18, GRADIENT_COLORS.size)
        for (choice in GRADIENT_COLORS) {
            val stops = gradientStops(choice)
            assertEquals(3, stops.toSet().size)
            stops.forEach { assertTrue(choice.name, 1.05 / (luminance(it) + 0.05) >= 4.5) }
        }
        assertEquals(3, theirStops(strongCode(0)).size)
        assertEquals(SOFT_GRADIENTS[0].second, theirStops(softCode(0)))
        assertEquals(listOf(0xFF2F8F66), theirStops(0xFF2F8F66))
        assertEquals("Kék", oldAccentColor("BLUE").name)
        assertEquals("Zöld", oldAccentColor(null).name)
        assertEquals("Óceán", colorName(GRADIENT_COLORS[1].copy(name = "")))
        assertEquals("Egyedi", colorName(BASE_COLORS[0].copy(sat = 0.33f)))
    }
}
