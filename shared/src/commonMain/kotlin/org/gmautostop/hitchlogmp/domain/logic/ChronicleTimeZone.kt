package org.gmautostop.hitchlogmp.domain.logic

import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import kotlin.time.Instant

/** Moscow — the time zone of Guild races. */
const val MOSCOW_TIME_ZONE_ID = "Europe/Moscow"

/**
 * On JS without the js-joda time zone database the device zone is reported as "SYSTEM":
 * it works locally but means nothing on another device, so it is never stored.
 */
private const val UNNAMED_SYSTEM_ZONE_ID = "SYSTEM"

/** The device zone id to store in a new chronicle, or null if the platform can't name it. */
fun deviceTimeZoneId(device: TimeZone = TimeZone.currentSystemDefault()): String? =
    device.id.takeIf { it != UNNAMED_SYSTEM_ZONE_ID }

/**
 * Resolves a stored zone id. A missing (old chronicle), blank or unknown id falls back to [device].
 */
fun timeZoneOrDevice(id: String?, device: TimeZone = TimeZone.currentSystemDefault()): TimeZone {
    if (id.isNullOrBlank()) return device
    return try {
        TimeZone.of(id)
    } catch (e: IllegalTimeZoneException) {
        device
    }
}

/** The zone the chronicle's times are shown and entered in. */
val HitchLog.chronicleTimeZone: TimeZone
    get() = timeZoneOrDevice(timeZone)

/**
 * Zone ids for a picker, sorted, filtered by [query]: case-insensitive substring,
 * spaces match '_' (so "new york" finds "America/New_York").
 */
fun searchTimeZoneIds(
    query: String,
    available: Collection<String> = TimeZone.availableZoneIds,
): List<String> {
    val normalized = query.trim().replace(' ', '_')
    return available
        .filter { normalized.isEmpty() || it.contains(normalized, ignoreCase = true) }
        .sorted()
}

/**
 * The moment a record is stored with (see [storedTimeFor]), with [entered] and [existing]
 * interpreted in the chronicle's [timeZone].
 *
 * @param existing Stored moments of other records of the log; only those in [entered]'s minute matter.
 */
fun storedInstantFor(entered: LocalDateTime, existing: List<Instant>, timeZone: TimeZone): Instant =
    storedTimeFor(entered, existing.map { it.toLocalDateTime(timeZone) }).toInstant(timeZone)
