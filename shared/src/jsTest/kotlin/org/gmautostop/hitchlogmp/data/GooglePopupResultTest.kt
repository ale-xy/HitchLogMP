package org.gmautostop.hitchlogmp.data

import org.gmautostop.hitchlogmp.domain.LinkResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GooglePopupResultTest {
    @Test
    fun mapsConflictAndCancellationCodes() {
        assertEquals(LinkResult.ALREADY_IN_USE, googlePopupLinkResultForCode("auth/credential-already-in-use"))
        assertEquals(LinkResult.CANCELLED, googlePopupLinkResultForCode("auth/popup-closed-by-user"))
    }

    @Test
    fun leavesUnexpectedErrorsForNormalErrorHandling() {
        assertNull(googlePopupLinkResultForCode("auth/network-request-failed"))
    }
}
