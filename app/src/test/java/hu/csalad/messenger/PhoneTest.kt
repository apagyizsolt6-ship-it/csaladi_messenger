package hu.csalad.messenger

import hu.csalad.messenger.data.callRecord
import hu.csalad.messenger.data.missedCall
import hu.csalad.messenger.data.phoneNumbers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneTest {
    private fun found(text: String) = phoneNumbers(text).map { text.substring(it) }

    @Test
    fun findsHungarianNumbers() {
        assertEquals(listOf("+36 30 123 4567"), found("Hívd: +36 30 123 4567!"))
        assertEquals(listOf("06301234567"), found("06301234567"))
        assertEquals(listOf("30/123-4567"), found("a száma 30/123-4567"))
    }

    @Test
    fun ignoresDatesAndAmounts() {
        assertEquals(emptyList<String>(), found("2026-12-31 1 500 000 Ft, 12345678901"))
    }

    @Test
    fun recognizesMissedCalls() {
        assertEquals(false, missedCall(callRecord(false, null)))
        assertEquals(true, missedCall(callRecord(true, null)))
        assertNull(missedCall(callRecord(true, 5_000)))
    }
}
