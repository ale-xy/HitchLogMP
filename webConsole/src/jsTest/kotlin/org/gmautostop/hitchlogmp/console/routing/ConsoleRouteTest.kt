package org.gmautostop.hitchlogmp.console.routing

import kotlin.test.Test
import kotlin.test.assertEquals

class ConsoleRouteTest {
    @Test
    fun parsesKnownRoutes() {
        assertEquals(ConsoleRoute.Races, ConsoleRoute.parse("#/races"))
        assertEquals(ConsoleRoute.Races, ConsoleRoute.parse("races/"))
        assertEquals(ConsoleRoute.Logs, ConsoleRoute.parse("#/logs"))
        assertEquals(ConsoleRoute.Logs, ConsoleRoute.parse("#/logs/"))
        assertEquals(ConsoleRoute.Logs, ConsoleRoute.parse("logs"))
        assertEquals(ConsoleRoute.PublicRace("r1"), ConsoleRoute.parse("#/r/r1"))
        assertEquals(ConsoleRoute.PublicRace("r1", showChronicles = true), ConsoleRoute.parse("#/r/r1/chronicles"))
        assertEquals(ConsoleRoute.PublicChronicle("r1", "crew-4"), ConsoleRoute.parse("#/r/r1/chronicles/crew-4"))
        assertEquals(ConsoleRoute.Default, ConsoleRoute.parse("#/r/r1/chronicles/bad crew"))
        assertEquals(ConsoleRoute.RaceSettings("abc_1-X"), ConsoleRoute.parse("#/races/abc_1-X/settings"))
    }

    @Test
    fun raceWithoutSectionOpensSettings() {
        assertEquals(ConsoleRoute.RaceSettings("r1"), ConsoleRoute.parse("#/races/r1"))
    }

    @Test
    fun emptyOrUnknownGivesDefault() {
        assertEquals(ConsoleRoute.Races, ConsoleRoute.Default)
        assertEquals(ConsoleRoute.Default, ConsoleRoute.parse(""))
        assertEquals(ConsoleRoute.Default, ConsoleRoute.parse("#"))
        assertEquals(ConsoleRoute.Default, ConsoleRoute.parse("#/nope"))
        assertEquals(ConsoleRoute.Legend("r1"), ConsoleRoute.parse("#/races/r1/legend"))
        assertEquals(ConsoleRoute.Default, ConsoleRoute.parse("#/races/bad id/settings"))
    }

    @Test
    fun hashRoundTrip() {
        listOf(
            ConsoleRoute.Races,
            ConsoleRoute.Logs,
            ConsoleRoute.PublicRace("r1"),
            ConsoleRoute.PublicRace("r1", showChronicles = true),
            ConsoleRoute.PublicChronicle("r1", "crew-4"),
            ConsoleRoute.RaceSettings("r1"),
            ConsoleRoute.Legend("r1"),
            ConsoleRoute.Participants("r1"),
            ConsoleRoute.ChronicleList("r1"),
            ConsoleRoute.Chronicle("r1", "crew-1"),
        ).forEach { route ->
            assertEquals(route, ConsoleRoute.parse(ConsoleRoute.toHash(route)))
        }
        assertEquals("#/races/r1/settings", ConsoleRoute.toHash(ConsoleRoute.RaceSettings("r1")))
        assertEquals("#/races/r1/legend", ConsoleRoute.toHash(ConsoleRoute.Legend("r1")))
    }
}
