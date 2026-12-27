package hu.csalad.messenger

import hu.csalad.messenger.data.CallInfo
import hu.csalad.messenger.data.callRecord
import hu.csalad.messenger.data.parseCallRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallRecordTest {
    @Test
    fun recordsCanBeReadBack() {
        assertEquals(CallInfo(false, null), parseCallRecord(callRecord(false, null)))
        assertEquals(CallInfo(true, "2:15"), parseCallRecord(callRecord(true, 135_000)))
        assertNull(parseCallRecord("Hívás · 2:15 körül"))
    }
}
