package hu.csalad.messenger

import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.endsRun
import hu.csalad.messenger.data.isQuiet
import hu.csalad.messenger.data.needsTimeHeader
import hu.csalad.messenger.data.readHeads
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatLayoutTest {
    private fun message(id: String, sender: String, at: Long) =
        Message(id, sender, Kind.TEXT, id, null, null, 0, at, emptyMap(), false)

    @Test
    fun timeHeaderOnlyAfterAPause() {
        assertTrue(needsTimeHeader(null, 1_000, ZoneOffset.UTC))
        assertFalse(needsTimeHeader(1_000, 61_000, ZoneOffset.UTC))
        assertTrue(needsTimeHeader(1_000, 901_000, ZoneOffset.UTC))
    }

    @Test
    fun avatarSitsByTheLastMessageOfARun() {
        val first = message("a", "anna", 1_000)
        assertFalse(endsRun(first, message("b", "anna", 2_000), ZoneOffset.UTC))
        assertTrue(endsRun(first, message("b", "me", 2_000), ZoneOffset.UTC))
        assertTrue(endsRun(first, message("b", "anna", 901_000), ZoneOffset.UTC))
        assertTrue(endsRun(first, null, ZoneOffset.UTC))
    }

    @Test
    fun quietHoursMayCrossMidnight() {
        assertTrue(isQuiet(23 * 60, 22 * 60, 7 * 60))
        assertTrue(isQuiet(6 * 60, 22 * 60, 7 * 60))
        assertFalse(isQuiet(7 * 60, 22 * 60, 7 * 60))
        assertFalse(isQuiet(12 * 60, 22 * 60, 7 * 60))
        assertTrue(isQuiet(13 * 60, 12 * 60, 14 * 60))
    }

    @Test
    fun headsSitUnderTheLastSeenMessage() {
        val messages = listOf(message("c", "me", 30), message("b", "me", 20), message("a", "anna", 10))
        val heads = readHeads(messages, mapOf("anna" to 25L, "bela" to 30L, "me" to 30L, "cili" to 1L), "me")
        assertEquals(mapOf("b" to listOf("anna"), "c" to listOf("bela")), heads)
        assertEquals(emptyMap<String, List<String>>(), readHeads(messages, mapOf("anna" to 12L), "me"))
    }
}
