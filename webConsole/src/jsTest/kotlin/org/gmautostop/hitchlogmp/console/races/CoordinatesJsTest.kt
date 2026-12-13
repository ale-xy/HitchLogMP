package org.gmautostop.hitchlogmp.console.races

import org.gmautostop.hitchlogmp.domain.logic.parseCoordinates
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CoordinatesJsTest {
    @Test
    fun browserRegexSupportsAcceptedCoordinateFormsAndRejectsGarbage() {
        assertEquals("-33.86880, 151.20930", parseCoordinates("-33.8688, 151.2093")?.canonical())
        assertEquals("59.50000, 30.25000", parseCoordinates("59.5 30.25")?.canonical())
        assertEquals("59.50000, 30.25000", parseCoordinates("N 59° 30' 00\" E 30° 15' 00\"")?.canonical())
        assertEquals("59.50000, 30.25000", parseCoordinates("59.5 N 30.25 E")?.canonical())
        assertEquals("59.50000, 30.25000", parseCoordinates("59.5 С, 30.25 В")?.canonical())
        assertEquals("-59.50000, 30.25000", parseCoordinates("59 30 S; 30 15 E")?.canonical())
        assertNull(parseCoordinates("abc55, xx37"))
    }
}
