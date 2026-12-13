package org.gmautostop.hitchlogmp.ui.races

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RaceLinksTest {
    @Test fun invalidMapLinksNeverReachPlatform() {
        for (link in listOf("аываываыва", "", "https://", "https:///map", "https://bad host", "file:///map", "tel:123", "javascript:alert(1)")) {
            assertFalse(openMapLink(link) { error("Unexpected open: $it") })
        }
    }

    @Test fun missingHandlerDoesNotCrash() {
        assertFalse(openMapLink("https://example.org/map") { throw IllegalArgumentException("Can't open") })
    }

    @Test fun passesMapQueryAndFragmentUnchanged() {
        val link = "https://yandex.ru/maps/?ll=31%2C31&z=10#map"
        assertTrue(openMapLink(" $link ") { assertEquals(link, it) })
    }
}
