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

    @Test fun contactsUseTheWholeValue() {
        val link = "https://wa.me/79991234567"
        assertEquals(link, contactUri(link))
        assertEquals("tel:+79991234567", contactUri("+7 (999) 123-45-67"))
        assertEquals("https://t.me/nick", contactUri("@nick"))
        assertEquals("https://t.me/nick", contactUri("@nick в Telegram"))
        assertEquals("https://t.me/nick", contactUri("t.me/nick"))
    }

    @Test fun unsupportedContactsHaveNoAction() {
        for (text in listOf("лучше вечером", "идентификатор 1234567", "@nick после 15", "+", "t.me/", "file:///map")) {
            assertEquals(null, contactUri(text), text)
        }
    }
}
