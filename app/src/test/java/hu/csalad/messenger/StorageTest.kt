package hu.csalad.messenger

import hu.csalad.messenger.data.CHUNK_BYTES
import hu.csalad.messenger.data.MAX_FILE_BYTES
import hu.csalad.messenger.data.chunkCount
import hu.csalad.messenger.data.sizeLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageTest {
    @Test
    fun onlyLargeFilesAreCut() {
        assertEquals(0, chunkCount(CHUNK_BYTES))
        assertEquals(2, chunkCount(CHUNK_BYTES + 1))
        // A szabályok legfeljebb 12 darabot engednek
        assertTrue(chunkCount(MAX_FILE_BYTES) <= 12)
    }

    @Test
    fun sizesAreReadable() {
        assertEquals("1 KB", sizeLabel(10))
        assertEquals("9,5 MB", sizeLabel(9_961_472))
        assertEquals("1,00 GiB", sizeLabel(1024L * 1024 * 1024))
    }
}
