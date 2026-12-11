package org.gmautostop.hitchlogmp.domain.race

import org.gmautostop.hitchlogmp.domain.logic.controlEndsAt
import org.gmautostop.hitchlogmp.domain.logic.effectiveStatus
import org.gmautostop.hitchlogmp.domain.logic.withControlEndsAt
import org.gmautostop.hitchlogmp.domain.model.race.Legend
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceKind
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class RaceTimingTest {

    private val start = Instant.parse("2026-05-01T07:00:00Z")

    // Rest 9:00/9, КВП 40 h
    private val legend = Legend(restMinutes = 540, restParts = 9, controlTimeMinutes = 2400)

    @Test
    fun `given pair race when computing control end then male pair coefficient 0_9 and full rest are used`() {
        // 2400 / 0.9 = 2666.67 → 2667 min; + 540 rest
        assertEquals(start + (2667 + 540).minutes, controlEndsAt(start, legend, RaceKind.PAIR))
        assertEquals(start + (2667 + 540).minutes, controlEndsAt(start, legend, RaceKind.TEAM))
    }

    @Test
    fun `given solo race when computing control end then no coefficient is applied`() {
        assertEquals(start + (2400 + 540).minutes, controlEndsAt(start, legend, RaceKind.SOLO))
    }

    @Test
    fun `given control time divisible by 0_9 when computing control end then no rounding happens`() {
        val exact = legend.copy(controlTimeMinutes = 2700, restMinutes = 0)
        assertEquals(start + 3000.minutes, controlEndsAt(start, exact, RaceKind.PAIR))
    }

    @Test
    fun `given no rest when computing control end then rest counts as zero`() {
        assertEquals(start + 2400.minutes, controlEndsAt(start, legend.copy(restMinutes = null), RaceKind.SOLO))
    }

    @Test
    fun `given no start or no control time when computing control end then it is unknown`() {
        assertNull(controlEndsAt(null, legend, RaceKind.PAIR))
        assertNull(controlEndsAt(start, legend.copy(controlTimeMinutes = null), RaceKind.PAIR))
    }

    @Test
    fun `given race when recalculated then controlEndsAt follows start and legend`() {
        val race = Race(kind = RaceKind.SOLO, startAt = start, legend = legend, controlEndsAt = Instant.DISTANT_PAST)
        assertEquals(start + 2940.minutes, race.withControlEndsAt().controlEndsAt)
        assertNull(race.copy(startAt = null).withControlEndsAt().controlEndsAt)
    }

    private val published = Race(
        status = RaceStatus.PUBLISHED,
        startAt = start,
        controlEndsAt = start + 50.hours,
    )

    @Test
    fun `given published race when before start then it is published`() {
        assertEquals(RacePhase.PUBLISHED, effectiveStatus(published, start - 1.seconds))
    }

    @Test
    fun `given published race when between start and control end then it is running`() {
        assertEquals(RacePhase.RUNNING, effectiveStatus(published, start))
        assertEquals(RacePhase.RUNNING, effectiveStatus(published, start + 50.hours - 1.seconds))
    }

    @Test
    fun `given published race when control time is over then it is judging`() {
        assertEquals(RacePhase.JUDGING, effectiveStatus(published, start + 50.hours))
        assertEquals(RacePhase.JUDGING, effectiveStatus(published, start + 500.hours))
    }

    @Test
    fun `given draft or closed race when any time then stored status is shown`() {
        for (now in listOf(start - 1.hours, start + 1.hours, start + 100.hours)) {
            assertEquals(RacePhase.DRAFT, effectiveStatus(published.copy(status = RaceStatus.DRAFT), now))
            assertEquals(RacePhase.CLOSED, effectiveStatus(published.copy(status = RaceStatus.CLOSED), now))
        }
    }

    @Test
    fun `given published race without moments then it stays published or running`() {
        assertEquals(RacePhase.PUBLISHED, effectiveStatus(published.copy(startAt = null), start + 100.hours))
        assertEquals(RacePhase.RUNNING, effectiveStatus(published.copy(controlEndsAt = null), start + 100.hours))
    }
}
