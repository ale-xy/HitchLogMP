package org.gmautostop.hitchlogmp.ui.timezone

import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.offsetAt
import kotlin.time.Instant

/** A zone in the picker: platform name ("Германия"), IANA id and its current offset. */
data class TimeZoneOption(
    val id: String,
    val name: String,
    val offset: UtcOffset,
) {
    val offsetText: String get() = formatUtcOffset(offset)
}

/** IANA regions of real places; everything else (ACT, US/Eastern, Etc/GMT+3, SystemV/…) is a legacy alias. */
private val PLACE_REGIONS = setOf(
    "Africa", "America", "Antarctica", "Arctic", "Asia", "Atlantic", "Australia", "Europe", "Indian", "Pacific",
)

/** True for "Region/City" ids of real places ("Europe/Moscow", "America/Argentina/Buenos_Aires"). */
fun isPlaceZoneId(id: String): Boolean =
    id.contains('/') && id.substringBefore('/') in PLACE_REGIONS

/** Name from the zone id when the platform has none: "America/Argentina/Buenos_Aires" → "Buenos Aires". */
fun fallbackZoneName(id: String): String =
    id.substringAfterLast('/').replace('_', ' ')

/** The zone's display name: the platform's location name or [fallbackZoneName]. */
fun TimeZoneNames.nameOf(id: String, languageTag: String): String =
    location(id, languageTag)?.takeIf { it.isNotBlank() } ?: fallbackZoneName(id)

/** "UTC", "UTC+03:00", "UTC+05:30", "UTC-04:00". */
fun formatUtcOffset(offset: UtcOffset): String =
    if (offset.totalSeconds == 0) "UTC" else "UTC$offset"

/**
 * Options for the picker, sorted by name.
 *
 * Only "Region/City" ids are kept. Aliases of one place (Asia/Calcutta and Asia/Kolkata — both "Индия"
 * with the same offset) are collapsed by (name, current offset); from such a group [selectedId] is kept
 * if it is there, then the first of [preferredIds], otherwise the alphabetically first id.
 * [selectedId] is always present, even if it is not a "Region/City" id (e.g. "UTC").
 */
fun buildTimeZoneOptions(
    ids: Collection<String>,
    names: TimeZoneNames,
    languageTag: String,
    now: Instant,
    selectedId: String? = null,
    preferredIds: List<String> = emptyList(),
): List<TimeZoneOption> {
    val candidates = ids.filter { isPlaceZoneId(it) || it == selectedId }.toSet()
    val priority = listOfNotNull(selectedId) + preferredIds
    val withoutPlatformName = mutableSetOf<String>()
    return candidates
        .mapNotNull { id ->
            val platformName = names.location(id, languageTag)?.takeIf { it.isNotBlank() }
            // ICU without a translation returns the city from the id ("Coyhaique"): not a real name either
            if (platformName == null || platformName == fallbackZoneName(id)) withoutPlatformName += id
            optionOrNull(id, platformName ?: fallbackZoneName(id), now)
        }
        .groupBy { it.name to it.offset }
        .values
        .map { group ->
            priority.firstNotNullOfOrNull { preferred -> group.find { it.id == preferred } }
                ?: group.minBy { it.id }
        }
        // Zones the platform has no name for (newer zones on older ICU) have names from the id
        // in another script; they go after the named ones instead of mixing into the alphabet
        .sortedWith(
            compareBy(
                { it.id in withoutPlatformName },
                { it.name.lowercase() },
                { it.offset.totalSeconds },
                { it.id }
            )
        )
}

private fun optionOrNull(id: String, name: String, now: Instant): TimeZoneOption? =
    try {
        TimeZoneOption(id = id, name = name, offset = TimeZone.of(id).offsetAt(now))
    } catch (e: IllegalTimeZoneException) {
        null
    }

/**
 * Search by name and by id: case-insensitive substring, spaces in the query match '_' in ids
 * ("new york" finds America/New_York). With an empty query the selected zone comes first,
 * so it is visible without scrolling.
 */
fun filterTimeZoneOptions(
    options: List<TimeZoneOption>,
    query: String,
    selectedId: String?,
): List<TimeZoneOption> {
    val text = query.trim()
    if (text.isEmpty()) {
        val selected = options.filter { it.id == selectedId }
        return selected + (options - selected.toSet())
    }
    val idText = text.replace(' ', '_')
    return options.filter { it.name.contains(text, ignoreCase = true) || it.id.contains(idText, ignoreCase = true) }
}

/** "Москва, UTC+03:00" — for the chronicle settings row. */
fun formatTimeZoneShort(zone: TimeZone, names: TimeZoneNames, languageTag: String, now: Instant): String =
    "${names.nameOf(zone.id, languageTag)}, ${formatUtcOffset(zone.offsetAt(now))}"

/** "Москва (Europe/Moscow, UTC+03:00)" — for exports: the id keeps it unambiguous. */
fun formatTimeZoneFull(zone: TimeZone, names: TimeZoneNames, languageTag: String, now: Instant): String =
    "${names.nameOf(zone.id, languageTag)} (${zone.id}, ${formatUtcOffset(zone.offsetAt(now))})"
