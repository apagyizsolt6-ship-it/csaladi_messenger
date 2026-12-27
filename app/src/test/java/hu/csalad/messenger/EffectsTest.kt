package hu.csalad.messenger

import hu.csalad.messenger.data.Effect
import hu.csalad.messenger.data.effectFor
import hu.csalad.messenger.data.inviteCode
import hu.csalad.messenger.data.inviteContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EffectsTest {
    @Test
    fun wordsStartEffects() {
        assertEquals(Effect.HEARTS, effectFor("Nagyon SZERETLEK"))
        assertEquals(Effect.CONFETTI, effectFor("Boldog szülinapot!"))
        assertEquals(Effect.SNOW, effectFor("Boldog karácsonyt ❤️"))
        assertNull(effectFor("Megjöttem"))
    }

    @Test
    fun onlyInviteCodesAreRead() {
        assertEquals("ABCDEFGHJKMN", inviteCode(inviteContent("ABCDEFGHJKMN")))
        assertNull(inviteCode("https://example.com"))
    }
}
