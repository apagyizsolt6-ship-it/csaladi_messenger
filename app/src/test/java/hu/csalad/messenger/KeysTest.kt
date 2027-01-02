package hu.csalad.messenger

import hu.csalad.messenger.data.Keys
import hu.csalad.messenger.data.Typed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeysTest {
    private fun end(text: String) = Typed(text, text.length)

    @Test fun insertReplacesSelection() {
        assertEquals(Typed("aXd", 2), Keys.insert(Typed("abcd", 1, 3), "X"))
    }

    @Test fun doubleSpaceMakesPeriod() {
        assertEquals("szia. ", Keys.space(end("szia "), true).text)
        assertEquals("szia  ", Keys.space(end("szia "), false).text)
        assertEquals("szia.  ", Keys.space(end("szia. "), true).text)
    }

    @Test fun backspaceRemovesWholeEmoji() {
        assertEquals("a", Keys.backspace(end("a❤️")).text)
        assertEquals("a", Keys.backspace(end("a👨‍👩‍👦")).text)
        assertEquals("a🇭🇺", Keys.backspace(end("a🇭🇺🇭🇺")).text)
        assertEquals("", Keys.backspace(end("")).text)
    }

    @Test fun deleteWordAndMove() {
        assertEquals("egy ", Keys.deleteWord(end("egy kettő ")).text)
        assertEquals(1, Keys.move(end("a👍"), -1).start)
        assertEquals(3, Keys.move(Typed("a👍", 1), 5).start)
    }

    @Test fun sentenceStart() {
        assertTrue(Keys.startsSentence(end("")))
        assertTrue(Keys.startsSentence(end("Jó. ")))
        assertFalse(Keys.startsSentence(end("Jó.")))
        assertFalse(Keys.startsSentence(end("Jó ")))
    }

    @Test fun suggestions() {
        val counts = mapOf("haza" to 2, "hazaértem" to 5, "hol" to 9)
        assertEquals(listOf("hazaértem", "haza"), Keys.suggest(end("ha"), counts))
        assertEquals(listOf("HAZAÉRTEM", "HAZA"), Keys.suggest(end("HA"), counts))
        assertEquals("Szia Hazaértem ", Keys.complete(end("Szia Haz"), "Hazaértem").text)
    }
}
