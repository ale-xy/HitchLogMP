package org.gmautostop.hitchlogmp.domain.logic

import kotlinx.datetime.TimeZone
import org.gmautostop.hitchlogmp.domain.model.race.CrewCategory
import org.gmautostop.hitchlogmp.domain.model.race.Legend
import org.gmautostop.hitchlogmp.domain.model.race.RACE_TIME_ZONE
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceCancellation
import org.gmautostop.hitchlogmp.domain.model.race.RaceKind
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** The race's zone; an unknown id falls back to Moscow. */
fun Race.zone(): TimeZone =
    runCatching { TimeZone.of(timeZone) }.getOrElse { TimeZone.of(RACE_TIME_ZONE) }

/**
 * The latest moment anyone can still legally be on the course — end of the control time for all.
 *
 * Moving time = (finish − start − rest used) × coefficient must not exceed КВП
 * ([Legend.controlTimeMinutes]). So a crew's latest finish is
 *   start + full rest + КВП / coefficient,
 * and the latest over all categories of the race is given by the smallest coefficient:
 *   SOLO:        start + rest + КВП                 (no coefficient)
 *   PAIR / TEAM: start + rest + ⌈КВП / 0.9⌉          (male pairs)
 * Rounded up to whole minutes. Null when the start or КВП is not set; no rest counts as 0.
 *
 * TO VERIFY with the rules of the Guild: whether the control time of male/female pairs is really
 * КВП / coefficient, and whether the full rest is added (docs/RACE_SERVICE_ARCHITECTURE.md §4).
 */
fun controlEndsAt(startAt: Instant?, legend: Legend, kind: RaceKind): Instant? {
    val controlTime = legend.controlTimeMinutes ?: return null
    if (startAt == null) return null
    val category = if (kind == RaceKind.SOLO) CrewCategory.MIXED else CrewCategory.entries.minBy { it.coefficient }
    // ⌈КВП / (num/den)⌉ = ⌈КВП × den / num⌉
    val movingLimit = ceilDiv(controlTime.toLong() * category.coefficientDenominator, category.coefficientNumerator.toLong())
    val rest = (legend.restMinutes ?: 0).toLong()
    return startAt + (rest + movingLimit).minutes
}

fun Race.withControlEndsAt(): Race = copy(controlEndsAt = controlEndsAt(startAt, legend, kind))

/**
 * Status shown to people. Stored DRAFT and CLOSED are shown as is; a PUBLISHED race is
 * RUNNING from [Race.startAt] and JUDGING from [Race.controlEndsAt] (until «Закрыть гонку»).
 * Without the moments it stays PUBLISHED (or RUNNING if only the start is known).
 * Rules use the same fields against request.time.
 */
fun effectiveStatus(race: Race, now: Instant): RacePhase {
    return when (race.cancellation) {
        RaceCancellation.IN_PROGRESS -> RacePhase.CANCELLING
        RaceCancellation.COMPLETED -> RacePhase.CANCELLED
        null -> scheduledPhase(race, now)
    }
}

private fun scheduledPhase(race: Race, now: Instant): RacePhase = when (race.status) {
    RaceStatus.DRAFT -> RacePhase.DRAFT
    RaceStatus.CLOSED -> RacePhase.CLOSED
    RaceStatus.PUBLISHED -> {
        val start = race.startAt
        val controlEnd = race.controlEndsAt
        when {
            start == null || now < start -> RacePhase.PUBLISHED
            controlEnd == null || now < controlEnd -> RacePhase.RUNNING
            else -> RacePhase.JUDGING
        }
    }
}

private fun ceilDiv(a: Long, b: Long): Long = (a + b - 1) / b
