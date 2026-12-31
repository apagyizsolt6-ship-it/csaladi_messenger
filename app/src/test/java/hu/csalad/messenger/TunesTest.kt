package hu.csalad.messenger

import hu.csalad.messenger.data.TUNES
import hu.csalad.messenger.data.TuneGroup
import hu.csalad.messenger.data.frequency
import hu.csalad.messenger.data.parseNotes
import hu.csalad.messenger.data.wav
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TunesTest {
    @Test
    fun allTunesRender() {
        assertEquals(TUNES.size, TUNES.map { it.id }.toSet().size)
        assertTrue(TUNES.size >= 40)
        for (tune in TUNES) {
            val millis = parseNotes(tune).sumOf { it.second }
            val limit = if (tune.group == TuneGroup.MESSAGE) 1_500 else 30_000
            assertTrue("${tune.name}: $millis", millis in 100..limit)
            val bytes = wav(tune)
            assertTrue(bytes.size > 1_000)
            assertEquals("RIFF", String(bytes, 0, 4))
        }
    }

    @Test
    fun notesHaveTheRightPitch() {
        assertEquals(440.0, frequency("A4"), 0.001)
        assertEquals(880.0, frequency("A5"), 0.001)
        assertEquals(261.626, frequency("C4"), 0.01)
    }
}
