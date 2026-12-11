package org.gmautostop.hitchlogmp.console.races

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format.char
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.gmautostop.hitchlogmp.dateFormat
import org.gmautostop.hitchlogmp.dateTimeFormat
import org.gmautostop.hitchlogmp.domain.model.race.RACE_TIME_ZONE
import org.gmautostop.hitchlogmp.domain.model.race.Race
import kotlin.time.Instant

// Race times are shown and entered in the race's zone (Moscow), never in the browser's zone.

/** The race's zone; an unknown id falls back to Moscow. */
fun Race.zone(): TimeZone =
    runCatching { TimeZone.of(timeZone) }.getOrElse { TimeZone.of(RACE_TIME_ZONE) }

/** `dd.MM.yyyy HH:mm` in [zone]. */
fun Instant.formatDateTime(zone: TimeZone): String = dateTimeFormat.format(toLocalDateTime(zone))

/** `dd.MM.yyyy` in [zone]. */
fun Instant.formatDate(zone: TimeZone): String = dateFormat.format(toLocalDateTime(zone).date)

private val dayMonthFormat = LocalDateTime.Format {
    dayOfMonth(); char('.'); monthNumber()
}

private val shortTimeFormat = LocalDateTime.Format {
    hour(kotlinx.datetime.format.Padding.NONE); char(':'); minute()
}

/** `16.05` in [zone] (status step notes). */
fun Instant.formatDayMonth(zone: TimeZone): String = dayMonthFormat.format(toLocalDateTime(zone))

/** `9:00` in [zone] (status step notes). */
fun Instant.formatShortTime(zone: TimeZone): String = shortTimeFormat.format(toLocalDateTime(zone))

/** `16.05.2026` (spaces around are ignored) → date; anything else → null. */
fun parseDate(text: String): LocalDate? = runCatching { dateFormat.parse(text.trim()) }.getOrNull()

/** Start moment of a race given only its date: the beginning of that day in [zone]. */
fun LocalDate.startOfDay(zone: TimeZone): Instant = LocalDateTime(this, LocalTime(0, 0)).toInstant(zone)
