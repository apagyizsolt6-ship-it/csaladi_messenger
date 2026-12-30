package hu.csalad.messenger

import hu.csalad.messenger.data.Answer
import hu.csalad.messenger.data.Reply
import hu.csalad.messenger.data.Request
import hu.csalad.messenger.data.dueOptions
import hu.csalad.messenger.data.leftLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class RequestTest {
    private val zone = ZoneId.of("Europe/Budapest")
    private fun at(hour: Int) = ZonedDateTime.of(2026, 12, 30, hour, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun pastDeadlinesAreNotOffered() {
        assertEquals(4, dueOptions(at(12), zone).size)
        assertEquals(listOf("1 órán belül", "Holnap estig"), dueOptions(at(22), zone).map { it.first })
    }

    @Test
    fun remainingTime() {
        assertEquals("még 4 óra 20 perc", leftLabel(at(17), at(12) + 40 * 60_000))
        assertEquals("még 1 óra", leftLabel(at(13), at(12)))
        assertEquals("lejárt", leftLabel(at(12), at(13)))
    }

    @Test
    fun openUntilDoneOrRefused() {
        val request = Request(listOf("n"), answers = mapOf("n" to Reply(Answer.LATER, 1)))
        assertTrue(request.isOpenFor("n"))
        assertFalse(request.isOpenFor("m"))
        assertFalse(request.copy(answers = mapOf("n" to Reply(Answer.DONE, 2))).isOpenFor("n"))
    }
}
