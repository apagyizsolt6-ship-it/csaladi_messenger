package hu.csalad.messenger

import hu.csalad.messenger.data.Kind
import hu.csalad.messenger.data.Message
import hu.csalad.messenger.data.albums
import hu.csalad.messenger.data.isVideoName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumTest {
    private fun message(id: String, at: Long, sender: String = "a", kind: String = Kind.IMAGE) =
        Message(id, sender, kind, "", null, null, 0, at, emptyMap(), false)

    @Test
    fun consecutiveImagesFormOneAlbum() {
        val result = albums(listOf(message("3", 3000), message("2", 2000), message("1", 1000)))
        assertEquals(listOf("1", "2", "3"), result.getValue("3").map { it.id })
    }

    @Test
    fun otherSenderTextOrPauseSplits() {
        assertTrue(albums(listOf(message("2", 2000, "b"), message("1", 1000))).isEmpty())
        assertTrue(albums(listOf(message("2", 2000, kind = Kind.TEXT), message("1", 1000))).isEmpty())
        assertTrue(albums(listOf(message("2", 500_000), message("1", 1000))).isEmpty())
    }

    @Test
    fun videoByName() {
        assertTrue(isVideoName("nyaralas.MP4"))
        assertTrue(!isVideoName("jegy.pdf"))
    }
}
