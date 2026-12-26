package hu.csalad.messenger

import hu.csalad.messenger.data.isOnlyEmoji
import hu.csalad.messenger.data.pinHash
import hu.csalad.messenger.data.safeFileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextTest {
    @Test
    fun fileNamesCannotEscapeTheFolder() {
        assertEquals("_.._titok.txt", safeFileName("../../titok.txt"))
        assertEquals("fajl", safeFileName("  .. "))
        assertEquals(80, safeFileName("a".repeat(200) + ".pdf").length)
        assertTrue(safeFileName("a".repeat(200) + ".pdf").endsWith(".pdf"))
    }

    @Test
    fun onlyShortEmojiMessagesAreBig() {
        assertTrue(isOnlyEmoji("😍"))
        assertTrue(isOnlyEmoji("❤️👍🏽"))
        assertTrue(isOnlyEmoji("👨\u200D👩\u200D👧"))
        assertTrue(isOnlyEmoji("🇭🇺"))
        assertFalse(isOnlyEmoji("szia 😍"))
        assertFalse(isOnlyEmoji("😂😂😂😂"))
        assertFalse(isOnlyEmoji("123"))
        assertFalse(isOnlyEmoji(""))
    }

    @Test
    fun pinIsStoredSalted() {
        assertEquals(pinHash("1234", "a"), pinHash("1234", "a"))
        assertNotEquals(pinHash("1234", "a"), pinHash("1234", "b"))
        assertNotEquals(pinHash("1234", "a"), pinHash("1235", "a"))
    }
}
