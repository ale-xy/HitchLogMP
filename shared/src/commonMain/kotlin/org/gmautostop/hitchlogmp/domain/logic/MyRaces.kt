package org.gmautostop.hitchlogmp.domain.logic

import kotlin.time.Instant
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase
import org.gmautostop.hitchlogmp.domain.model.race.MyRace

/** Time based grouping for the participant's race list. JUDGING is already past. */
data class MyRaceGroups(val upcoming: List<MyRace>, val past: List<MyRace>)

fun groupMyRaces(races: List<MyRace>, now: Instant): MyRaceGroups {
    val ordered = races.sortedWith(compareBy<MyRace> { it.race.startAt ?: Instant.DISTANT_FUTURE }.thenBy { it.race.id })
    val (past, upcoming) = ordered.partition { effectiveStatus(it.race, now) in setOf(RacePhase.JUDGING, RacePhase.CLOSED, RacePhase.CANCELLING, RacePhase.CANCELLED) }
    return MyRaceGroups(upcoming = upcoming, past = past.asReversed())
}
