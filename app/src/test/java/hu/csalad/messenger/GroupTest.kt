package hu.csalad.messenger

import hu.csalad.messenger.data.GroupPeer
import hu.csalad.messenger.data.activePeers
import hu.csalad.messenger.data.isOfferer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GroupTest {
    @Test
    fun staleAndOwnEntriesAreIgnored() {
        val now = 1_000_000L
        val peers = listOf(
            GroupPeer("en", "1", false, now),
            GroupPeer("el", "2", false, now - 1_000),
            GroupPeer("regi", "3", false, now - 600_000)
        )
        assertEquals(listOf("el"), activePeers(peers, "en", now).map { it.uid })
    }

    @Test
    fun exactlyOneSideOffers() {
        assertNotEquals(isOfferer("a", "b"), isOfferer("b", "a"))
    }
}
