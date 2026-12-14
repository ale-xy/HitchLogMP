package org.gmautostop.hitchlogmp.domain.race

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import org.gmautostop.hitchlogmp.loadTimeZoneDatabase
import org.gmautostop.hitchlogmp.domain.logic.groupMyRaces
import org.gmautostop.hitchlogmp.domain.logic.zone
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import org.gmautostop.hitchlogmp.domain.model.race.MyRace

class MyRacesTest {
    init { loadTimeZoneDatabase() }

    @Test fun raceZonePreservesValidIdsAndFallsBackForUnknownIds() {
        assertEquals("Asia/Tokyo", Race(timeZone = "Asia/Tokyo").zone().id)
        assertEquals("Europe/Moscow", Race(timeZone = "Unknown/Zone").zone().id)
    }

    @Test fun `judging transition moves race to past`() {
        val race = Race(id = "race", status = RaceStatus.PUBLISHED,
            startAt = Instant.parse("2026-01-01T00:00:00Z"),
            controlEndsAt = Instant.parse("2026-01-03T00:00:00Z"))
        val mine = MyRace(race, 17)
        assertEquals(listOf(mine), groupMyRaces(listOf(mine), Instant.parse("2026-01-02T00:00:00Z")).upcoming)
        assertEquals(listOf(mine), groupMyRaces(listOf(mine), Instant.parse("2026-01-03T00:00:00Z")).past)
    }

    @Test fun `closed and draft races are past and upcoming respectively`() {
        val draft = Race(id = "draft", status = RaceStatus.DRAFT)
        val closed = Race(id = "closed", status = RaceStatus.CLOSED)
        val groups = groupMyRaces(listOf(MyRace(closed, null), MyRace(draft, null)), Instant.parse("2026-01-01T00:00:00Z"))
        assertEquals(listOf(MyRace(draft, null)), groups.upcoming)
        assertEquals(listOf(MyRace(closed, null)), groups.past)
    }
}
