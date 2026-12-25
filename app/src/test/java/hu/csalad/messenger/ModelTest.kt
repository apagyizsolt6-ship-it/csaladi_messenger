package hu.csalad.messenger

import hu.csalad.messenger.data.Chat
import hu.csalad.messenger.data.FAMILY_CHAT
import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.Presence
import hu.csalad.messenger.data.presenceLabel
import hu.csalad.messenger.data.searchKey
import hu.csalad.messenger.data.searchMessages
import hu.csalad.messenger.data.dayLabel
import hu.csalad.messenger.data.directChatId
import hu.csalad.messenger.data.displayCode
import hu.csalad.messenger.data.durationLabel
import hu.csalad.messenger.data.listTimeLabel
import hu.csalad.messenger.data.newInviteCode
import hu.csalad.messenger.data.normalizeCode
import hu.csalad.messenger.data.otherMember
import hu.csalad.messenger.data.previewText
import hu.csalad.messenger.data.reactionCounts
import hu.csalad.messenger.data.seenBy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ModelTest {
    private val zone = ZoneId.of("Europe/Budapest")

    @Test
    fun `a kettes cseveges azonositoja mindket oldalrol ugyanaz`() {
        assertEquals("anya_apa", directChatId("apa", "anya"))
        assertEquals(directChatId("apa", "anya"), directChatId("anya", "apa"))
        assertEquals("anya", otherMember("anya_apa", "apa"))
        assertNull(otherMember(FAMILY_CHAT, "apa"))
    }

    @Test
    fun `olvasatlan csak a masiktol jott ujabb uzenet`() {
        val chat = Chat("x", lastSender = "anya", lastAt = 100, readAt = mapOf("apa" to 50L))
        assertTrue(chat.isUnreadFor("apa"))
        assertFalse(chat.isUnreadFor("anya"))
        assertFalse(chat.copy(readAt = mapOf("apa" to 100L)).isUnreadFor("apa"))
        assertFalse(Chat("x").isUnreadFor("apa"))
    }

    @Test
    fun `a meghivokod a megjelenitett alakbol is visszaolvashato`() {
        repeat(50) {
            val code = newInviteCode()
            assertEquals(12, code.length)
            assertEquals(code, normalizeCode(displayCode(code).lowercase()))
        }
        assertEquals("ABCD-EFGH-JKMN", displayCode("ABCDEFGHJKMN"))
    }

    @Test
    fun `latta es reakciok`() {
        assertEquals(setOf("anya"), seenBy(100, mapOf("apa" to 100L, "anya" to 120L, "peti" to 90L), "apa"))
        assertEquals(listOf("👍" to 2, "😂" to 1), reactionCounts(mapOf("a" to "👍", "b" to "😂", "c" to "👍")))
    }

    @Test
    fun `elerhetoseg es kereses`() {
        val today = LocalDate.of(2026, 12, 25)
        val millis = ZonedDateTime.of(2026, 12, 25, 8, 5, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("Online", presenceLabel(Presence(true, millis), millis + 60_000, today, zone))
        assertEquals("Utoljára itt: 08:05", presenceLabel(Presence(true, millis), millis + 600_000, today, zone))
        assertNull(presenceLabel(null, millis, today, zone))
        assertEquals("arvizturo tukorfurogep", searchKey("Árvíztűrő TÜKÖRFÚRÓGÉP"))
        val message = Message("1", "a", Kind.TEXT, "Hozz kenyeret!", null, null, 0, 0, emptyMap(), false)
        assertEquals(1, searchMessages(listOf(message), "KENYÉR").size)
        assertEquals(0, searchMessages(listOf(message), "k").size)
    }

    @Test
    fun `cimkek`() {
        assertEquals("📷 Kép", previewText(Kind.IMAGE, ""))
        assertEquals("egy kettő", previewText(Kind.TEXT, "egy\nkettő"))
        assertEquals("1:05", durationLabel(65_400))
        val today = LocalDate.of(2026, 12, 25)
        assertEquals("Ma", dayLabel(today, today))
        assertEquals("Tegnap", dayLabel(today.minusDays(1), today))
        val millis = ZonedDateTime.of(2026, 12, 25, 8, 5, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("08:05", listTimeLabel(millis, today, zone))
        assertEquals("Tegnap", listTimeLabel(millis, today.plusDays(1), zone))
    }
}
