package hu.csalad.messenger

import hu.csalad.messenger.data.ICON_MAX_HEADS
import hu.csalad.messenger.data.IconStyle
import hu.csalad.messenger.data.iconSpots
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconLayoutTest {
    @Test
    fun everyStyleHasOneSpotPerMember() {
        for (style in IconStyle.entries) {
            for (n in 0..8) {
                assertEquals("$style $n", minOf(n, ICON_MAX_HEADS), iconSpots(style, n).size)
            }
        }
    }

    @Test
    fun headsStayInsideARoundIcon() {
        for (style in IconStyle.entries) {
            for (n in 1..ICON_MAX_HEADS) {
                for (spot in iconSpots(style, n)) {
                    val reach = hypot(spot.x - 50f, spot.y - 50f) + spot.r
                    assertTrue("$style $n $spot", reach <= 51f)
                }
            }
        }
    }
}
