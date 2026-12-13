package org.gmautostop.hitchlogmp.domain.logic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CoordinatesTest {
    @Test
    fun acceptsDecimalDegreesAndCanonicalizesToFivePlaces() {
        assertEquals("59.50000, 30.25000", parseCoordinates("59.5, 30.25")?.canonical())
        assertEquals("-33.86880, -151.20930", parseCoordinates("-33.8688, -151.2093")?.canonical())
        assertEquals("59.50000, 30.25000", parseCoordinates("59.5 30.25")?.canonical())
        assertEquals("59.50000, 30.25000", parseCoordinates("59,5; 30,25")?.canonical())
        assertEquals("-33.86880, 151.20930", parseCoordinates("33.8688 S, 151.2093 E")?.canonical())
        assertEquals("59.50000, 30.25000", parseCoordinates("N 59.5 E 30.25")?.canonical())
        assertEquals("59.50000, 30.25000", parseCoordinates("59.5 N 30.25 E")?.canonical())
    }

    @Test
    fun acceptsDegreesMinutesAndSecondsWithDirectionsInEitherAxisOrder() {
        assertEquals("59.50000, 30.25000", parseCoordinates("59° 30' 00\" N, 30° 15' 00\" E")?.canonical())
        assertEquals("59.50000, 30.25000", parseCoordinates("30°15' E; N 59°30'")?.canonical())
        assertEquals("-59.50000, -30.25000", parseCoordinates("59 30 0 Ю.Ш., 30 15 0 З.Д.")?.canonical())
        assertEquals("59.50000, 30.25000", parseCoordinates("59.5 С, 30.25 В")?.canonical())
    }

    @Test
    fun rejectsBadMinutesDirectionsAndOutOfRangeValues() {
        assertNull(parseCoordinates("91, 30"))
        assertNull(parseCoordinates("59° 60' N, 30° E"))
        assertNull(parseCoordinates("59° N, 30° N"))
        assertNull(parseCoordinates("59, 181"))
        assertNull(parseCoordinates("abc55, xx37"))
    }
}
