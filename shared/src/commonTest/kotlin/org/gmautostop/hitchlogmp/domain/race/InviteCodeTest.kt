package org.gmautostop.hitchlogmp.domain.race

import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InviteCodeTest {

    @Test
    fun `alphabet has 31 unambiguous symbols`() {
        assertEquals(31, InviteCode.ALPHABET.length)
        assertEquals(31, InviteCode.ALPHABET.toSet().size)
        for (ambiguous in "01OIL") assertFalse(ambiguous in InviteCode.ALPHABET, "$ambiguous")
    }

    @Test
    fun `alphabet matches the regex in firestore rules`() {
        // firestore.rules: code.matches('^[2-9A-HJKMNP-Z]{8}$')
        val rulesClass = Regex("^[2-9A-HJKMNP-Z]$")
        val allowedByRules = (('0'..'9') + ('A'..'Z')).filter { rulesClass.matches(it.toString()) }
        assertEquals(InviteCode.ALPHABET.toList(), allowedByRules)
    }

    @Test
    fun `generated codes are valid`() {
        val random = Random(42)
        repeat(1000) {
            val code = InviteCode.generate(random)
            assertEquals(8, code.length)
            assertTrue(InviteCode.isValid(code), code)
        }
    }

    @Test
    fun `typed code is normalized - case, spaces and dash are ignored`() {
        assertEquals("K7QF2MXA", InviteCode.normalize("K7QF-2MXA"))
        assertEquals("K7QF2MXA", InviteCode.normalize(" k7qf 2mxa \n"))
        assertEquals("K7QF2MXA", InviteCode.normalize("K7QF2MXA"))
    }

    @Test
    fun `invalid codes are rejected`() {
        for (bad in listOf("", "K7QF-2MX", "K7QF-2MXAB", "K7QF-2MX0", "K7QF-2MXO", "K7QF-2MX1", "K7QF-2MXI", "K7QF-2MXL", "K7QF_2MXA", "К7QF2MXA")) {
            assertNull(InviteCode.normalize(bad), bad)
        }
    }

    @Test
    fun `code is formatted with a dash`() {
        assertEquals("K7QF-2MXA", InviteCode.format("K7QF2MXA"))
        assertEquals("ABC", InviteCode.format("ABC"))
    }
}
