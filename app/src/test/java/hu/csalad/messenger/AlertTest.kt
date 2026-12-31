package hu.csalad.messenger

import hu.csalad.messenger.data.FIND_TEXT
import hu.csalad.messenger.data.isAlert
import hu.csalad.messenger.data.sosText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertTest {
    @Test
    fun onlyFreshAlertsFromOthersRing() {
        val now = 10_000_000L
        assertTrue(isAlert(sosText(47.5, 19.0), "b", now - 1_000, "a", now))
        assertTrue(isAlert(FIND_TEXT, "b", now - 1_000, "a", now))
        assertFalse(isAlert(FIND_TEXT, "a", now - 1_000, "a", now))
        assertFalse(isAlert(FIND_TEXT, "b", now - 3_600_000, "a", now))
        assertFalse(isAlert("Szia", "b", now, "a", now))
    }
}
