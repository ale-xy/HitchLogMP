package org.gmautostop.hitchlogmp.domain.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChronicleSharePathTest {
    @Test
    fun recognizesOnlyTheShareRouteWithAValidOpaqueToken() {
        val token = "A_-".repeat(14) + "0"
        assertEquals(token, parseSharedChroniclePath("/c/$token"))
        assertNull(parseSharedChroniclePath("//$token"))
        assertNull(parseSharedChroniclePath("/c/${token.dropLast(1)}"))
        assertNull(parseSharedChroniclePath("/c/$token/records"))
        assertNull(parseSharedChroniclePath("/c/${token.dropLast(1)}="))
    }
}
