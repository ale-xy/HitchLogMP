package org.gmautostop.hitchlogmp.console.routing

import kotlin.test.Test
import kotlin.test.assertEquals

class ConsoleRouteTest {
    @Test
    fun parsesKnownRoutes() {
        assertEquals(ConsoleRoute.Logs, ConsoleRoute.parse("#/logs"))
        assertEquals(ConsoleRoute.Logs, ConsoleRoute.parse("#/logs/"))
        assertEquals(ConsoleRoute.Logs, ConsoleRoute.parse("logs"))
    }

    @Test
    fun emptyOrUnknownGivesDefault() {
        assertEquals(ConsoleRoute.Default, ConsoleRoute.parse(""))
        assertEquals(ConsoleRoute.Default, ConsoleRoute.parse("#"))
        assertEquals(ConsoleRoute.Default, ConsoleRoute.parse("#/nope"))
    }

    @Test
    fun hashRoundTrip() {
        val hash = ConsoleRoute.toHash(ConsoleRoute.Logs)
        assertEquals("#/logs", hash)
        assertEquals(ConsoleRoute.Logs, ConsoleRoute.parse(hash))
    }
}
