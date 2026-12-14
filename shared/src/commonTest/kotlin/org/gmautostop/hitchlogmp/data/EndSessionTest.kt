package org.gmautostop.hitchlogmp.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class EndSessionTest {
    @Test
    fun offlineDeletionFailureStillSignsOutOnce() = runTest {
        var calls = 0
        val offline = IllegalStateException("offline")
        val failure = endSession(deleteAnonymous = { throw offline }, signOut = { calls++ })
        assertEquals(offline, failure)
        assertEquals(1, calls)
    }

    @Test
    fun anonymousCleanupPrecedesLocalSignOut() = runTest {
        val calls = mutableListOf<String>()
        endSession(deleteAnonymous = { calls.add("delete") }, signOut = { calls.add("signOut") })
        assertEquals(listOf("delete", "signOut"), calls)
    }

    @Test
    fun regularAccountOnlySignsOutLocally() = runTest {
        var calls = 0
        endSession(deleteAnonymous = null, signOut = { calls++ })
        assertEquals(1, calls)
    }

    @Test
    fun cancellationIsPropagated() = runTest {
        var signedOut = false
        assertFailsWith<CancellationException> {
            endSession(deleteAnonymous = { throw CancellationException() }, signOut = { signedOut = true })
        }
        assertFalse(signedOut)
    }
}
