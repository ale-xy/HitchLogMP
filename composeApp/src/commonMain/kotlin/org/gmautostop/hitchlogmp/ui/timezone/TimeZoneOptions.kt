package org.gmautostop.hitchlogmp.ui.timezone

import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.offsetAt
import org.gmautostop.hitchlogmp.domain.logic.MOSCOW_TIME_ZONE_ID
import kotlin.time.Instant

/** A zone in the picker: platform name ("Германия"), IANA id and its offset at the moment the list was built. */
data class TimeZoneOption(
    val id: String,
    val name: String,
    val offset: UtcOffset,
) {
    /** "UTC+03:00", "UTC-04:00" — for the screen. */
    val offsetText: String get() = formatUtcOffsetDisplay(offset)

    /** Region from the first part of the id; null for ids that are not "Region/City" ("UTC"). */
    val region: TimeZoneRegion? get() = TimeZoneRegion.of(id)
}

/** IANA regions of real places, in the order the picker shows them. */
enum class TimeZoneRegion(val prefix: String) {
    EUROPE("Europe"),
    ASIA("Asia"),
    AFRICA("Africa"),
    AMERICA("America"),
    ATLANTIC("Atlantic"),
    AUSTRALIA("Australia"),
    PACIFIC("Pacific"),
    INDIAN("Indian"),
    ANTARCTICA("Antarctica"),
    ARCTIC("Arctic");

    companion object {
        private val byPrefix = entries.associateBy { it.prefix }

        fun of(zoneId: String): TimeZoneRegion? =
            if (zoneId.contains('/')) byPrefix[zoneId.substringBefore('/')] else null
    }
}

/** True for "Region/City" ids of real places ("Europe/Moscow", "America/Argentina/Buenos_Aires"). */
fun isPlaceZoneId(id: String): Boolean = TimeZoneRegion.of(id) != null

/** Name from the zone id when the platform has none: "America/Argentina/Buenos_Aires" → "Buenos Aires". */
fun fallbackZoneName(id: String): String =
    id.substringAfterLast('/').replace('_', ' ')

/** The zone's display name: the platform's location name or [fallbackZoneName]. */
fun TimeZoneNames.nameOf(id: String, languageTag: String): String =
    location(id, languageTag)?.takeIf { it.isNotBlank() } ?: fallbackZoneName(id)

/** "UTC", "UTC+03:00", "UTC+05:30", "UTC-04:00" — for exports: zero is plain "UTC". */
fun formatUtcOffset(offset: UtcOffset): String =
    if (offset.totalSeconds == 0) "UTC" else formatUtcOffsetDisplay(offset)

/** "UTC+00:00", "UTC+03:00", "UTC-04:00" — for the screen: always sign, hours and minutes. */
fun formatUtcOffsetDisplay(offset: UtcOffset): String {
    val total = offset.totalSeconds
    val sign = if (total < 0) '-' else '+'
    val abs = kotlin.math.abs(total)
    return "UTC$sign${pad2(abs / 3600)}:${pad2(abs % 3600 / 60)}"
}

/** Wall clock "09:32" in a zone with [offset] at [now]. */
fun formatZoneClock(offset: UtcOffset, now: Instant): String {
    val secondsOfDay = (now.epochSeconds + offset.totalSeconds).mod(86_400L).toInt()
    return "${pad2(secondsOfDay / 3600)}:${pad2(secondsOfDay % 3600 / 60)}"
}

private fun pad2(value: Int): String = value.toString().padStart(2, '0')

/**
 * Alphabetical by name in the order of [collator] (the UI language's rules from the platform),
 * then by offset and id for equal names. With CLDR rules the UI language's script goes first, so
 * names the platform has no translation for ("Coyhaique" among Russian names) end up last.
 */
internal fun timeZoneOptionOrder(collator: Comparator<String>): Comparator<TimeZoneOption> =
    compareBy<TimeZoneOption, String>(collator) { it.name }
        .thenBy { it.offset.totalSeconds }
        .thenBy { it.id }

/** One zone, or null if the id is unknown. */
fun timeZoneOptionOf(id: String, names: TimeZoneNames, languageTag: String, now: Instant): TimeZoneOption? =
    try {
        TimeZoneOption(id = id, name = names.nameOf(id, languageTag), offset = TimeZone.of(id).offsetAt(now))
    } catch (e: IllegalTimeZoneException) {
        null
    }

/**
 * Options for the picker, sorted by name in the order of [languageTag] ([TimeZoneNames.collator]).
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
    return candidates
        .mapNotNull { id -> timeZoneOptionOf(id, names, languageTag, now) }
        .groupBy { it.name to it.offset }
        .values
        .map { group ->
            priority.firstNotNullOfOrNull { preferred -> group.find { it.id == preferred } }
                ?: group.minBy { it.id }
        }
        .sortedWith(timeZoneOptionOrder(names.collator(languageTag)))
}

/** Zones of one region for the picker's "all zones" list. */
data class TimeZoneGroup(
    val region: TimeZoneRegion,
    val options: List<TimeZoneOption>,
)

/**
 * Groups by region in [TimeZoneRegion] order; inside a region zones keep the order of [options]
 * (alphabetical, as [buildTimeZoneOptions] returns them).
 * Zones outside the regions ("UTC") are left out: the quick choice shows them when selected.
 */
fun groupTimeZoneOptions(options: List<TimeZoneOption>): List<TimeZoneGroup> {
    val byRegion = options.groupBy { it.region }
    return TimeZoneRegion.entries.mapNotNull { region ->
        byRegion[region]?.takeIf { it.isNotEmpty() }?.let { TimeZoneGroup(region, it) }
    }
}

/** Kind of quick-choice row; the UI picks title and subtitle by kind. */
enum class QuickChoiceKind {
    /** The chronicle's zone when it is neither the device zone nor Moscow: title — place, subtitle — id. */
    SELECTED,

    /** "Пояс устройства" with the device place as subtitle (device not in Moscow). */
    DEVICE,

    /** "Москва" / "Europe/Moscow" (device not in Moscow). */
    MOSCOW,

    /** One "Москва" / "Пояс устройства" row when the device is in Moscow. */
    MOSCOW_DEVICE,
}

data class QuickChoice(val kind: QuickChoiceKind, val option: TimeZoneOption)

/**
 * Quick choice rows, top to bottom: the selected zone first if it is not a shortcut itself
 * (so it is visible without scrolling), then the device zone and Moscow — one row when they coincide.
 */
fun quickChoices(
    selected: TimeZoneOption,
    device: TimeZoneOption,
    moscow: TimeZoneOption,
): List<QuickChoice> = buildList {
    if (selected.id != device.id && selected.id != MOSCOW_TIME_ZONE_ID) add(QuickChoice(QuickChoiceKind.SELECTED, selected))
    if (device.id == MOSCOW_TIME_ZONE_ID) {
        add(QuickChoice(QuickChoiceKind.MOSCOW_DEVICE, moscow))
    } else {
        add(QuickChoice(QuickChoiceKind.DEVICE, device))
        add(QuickChoice(QuickChoiceKind.MOSCOW, moscow))
    }
}

/** "Москва, UTC+03:00" — for the chronicle settings row. */
fun formatTimeZoneShort(zone: TimeZone, names: TimeZoneNames, languageTag: String, now: Instant): String =
    "${names.nameOf(zone.id, languageTag)}, ${formatUtcOffsetDisplay(zone.offsetAt(now))}"

/** "Москва (Europe/Moscow, UTC+03:00)" — for exports: the id keeps it unambiguous. */
fun formatTimeZoneFull(zone: TimeZone, names: TimeZoneNames, languageTag: String, now: Instant): String =
    "${names.nameOf(zone.id, languageTag)} (${zone.id}, ${formatUtcOffset(zone.offsetAt(now))})"
