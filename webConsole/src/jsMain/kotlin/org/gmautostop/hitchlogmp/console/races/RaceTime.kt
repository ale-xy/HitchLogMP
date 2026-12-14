package org.gmautostop.hitchlogmp.console.races

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format.char
import kotlinx.datetime.toLocalDateTime
import org.gmautostop.hitchlogmp.dateFormat
import org.gmautostop.hitchlogmp.dateTimeFormat
import kotlin.time.Instant

// Race times are shown and entered in the race's zone (Moscow), never in the browser's zone.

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
