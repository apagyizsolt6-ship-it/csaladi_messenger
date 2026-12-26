package hu.csalad.messenger

import hu.csalad.messenger.data.Span
import hu.csalad.messenger.data.parseFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test
    fun marksAreRemoved() {
        val result = parseFormat("ez *fontos* és _halk_ meg ~nem~")
        assertEquals("ez fontos és halk meg nem", result.text)
        assertEquals(listOf('*', '_', '~'), result.spans.map { it.mark })
        assertEquals(Span(3, 9, '*'), result.spans.first())
    }

    @Test
    fun nestedAndSingleLetter() {
        val result = parseFormat("*_igen_* *a*")
        assertEquals("igen a", result.text)
        assertEquals(3, result.spans.size)
    }

    @Test
    fun ordinaryTextStays() {
        for (text in listOf("2*3*4", "fajl_neve_uj.pdf", "* lista", "https://a.hu/_x_", "a ~ b")) {
            assertEquals(text, parseFormat(text).text)
        }
    }
}
