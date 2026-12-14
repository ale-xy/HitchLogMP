package org.gmautostop.hitchlogmp.ui.auth

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GooglePopupTest {
    @Test
    fun dismissalsAreSilentButBrowserAndProviderErrorsAreVisible() {
        for (code in listOf("popup-closed-by-user", "cancelled-popup-request", "user-cancelled")) {
            assertTrue(Exception("Firebase: Error (auth/$code).").isGooglePopupCancellation())
        }
        assertFalse(Exception("auth/popup-blocked").isGooglePopupCancellation())
        assertFalse(Exception("auth/unauthorized-domain").isGooglePopupCancellation())
        assertFalse(Exception().isGooglePopupCancellation())
    }
}
