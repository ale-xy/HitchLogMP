package org.gmautostop.hitchlogmp.ui.components

import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.offsetAt
import kotlin.time.Clock
import kotlin.time.Instant

/** "UTC", "UTC+03:00", "UTC+05:30", "UTC-04:00". */
fun formatUtcOffset(offset: UtcOffset): String =
    if (offset.totalSeconds == 0) "UTC" else "UTC$offset"

/** "Europe/Moscow (UTC+03:00)" — the zone id with its offset at [at] (offsets change with DST). */
fun formatTimeZone(zone: TimeZone, at: Instant = Clock.System.now()): String =
    "${zone.id} (${formatUtcOffset(zone.offsetAt(at))})"
