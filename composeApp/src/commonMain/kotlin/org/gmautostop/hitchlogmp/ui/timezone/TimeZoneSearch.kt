package org.gmautostop.hitchlogmp.ui.timezone

import kotlin.math.abs

/**
 * A search hit with the fragments to highlight.
 *
 * @param nameMatch Matched range in [TimeZoneOption.name], or null
 * @param idMatch Matched range in [TimeZoneOption.id]; only when the name didn't match
 * @param offsetMatch Matched range in the displayed offset ([TimeZoneOption.offsetText], "UTC+04:30"):
 *   sign and hours ("+04") for an hours-only query, sign, hours and minutes ("+04:30") otherwise; or null
 */
data class TimeZoneMatch(
    val option: TimeZoneOption,
    val nameMatch: IntRange? = null,
    val idMatch: IntRange? = null,
    val offsetMatch: IntRange? = null,
)

/**
 * Text normalized for matching, char-for-char (indices stay valid for highlighting):
 * lower case, «ё» = «е», «_» = space.
 */
internal fun normalizeForSearch(text: String): String = buildString(text.length) {
    text.forEach { ch ->
        append(
            when (val c = ch.lowercaseChar()) {
                'ё' -> 'е'
                '_' -> ' '
                else -> c
            }
        )
    }
}

private val CYRILLIC_TO_LATIN = mapOf(
    'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ж' to "zh", 'з' to "z",
    'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p",
    'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch",
    'ш' to "sh", 'щ' to "sch", 'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya",
)

/** Cyrillic → Latin for searching ids by a Russian query: «бер» → "ber". Other chars stay as they are. */
internal fun transliterate(normalizedQuery: String): String = buildString {
    normalizedQuery.forEach { ch -> append(CYRILLIC_TO_LATIN[ch] ?: ch.toString()) }
}

/**
 * Offset from a query like "3", "03", "+3", "-3", "−3" (U+2212, pasted from elsewhere), "+03:00", "5:30", "0530", "UTC+3", "GMT-4", "utc 3".
 *
 * @param sign +1 or -1; null when the query has no sign (matches both)
 * @param minutes Null for an hours-only query: it matches any minutes (+04:00 and +04:30)
 */
data class OffsetQuery(val sign: Int?, val hours: Int, val minutes: Int?) {

    fun matches(offsetSeconds: Int): Boolean {
        val absSeconds = abs(offsetSeconds)
        val signMatches = when (sign) {
            null -> true
            1 -> offsetSeconds >= 0
            else -> offsetSeconds <= 0
        }
        val timeMatches = if (minutes == null) {
            absSeconds / 3600 == hours
        } else {
            absSeconds == hours * 3600 + minutes * 60
        }
        return signMatches && timeMatches
    }

    /** Range to highlight in "UTC+04:30": "+04" for an hours-only query, "+04:30" with minutes. */
    val highlight: IntRange
        get() = OFFSET_SIGN_INDEX..OFFSET_SIGN_INDEX + if (minutes == null) 2 else 5
}

/** Index of the sign in "UTC+04:30". */
private const val OFFSET_SIGN_INDEX = 3

private val OFFSET_QUERY = Regex("""^(?:utc|gmt)?\s*([+\-−])?\s*(\d{1,2})(?::?(\d{2}))?$""")

/** Null if the query doesn't look like an offset. */
fun parseOffsetQuery(query: String): OffsetQuery? {
    val match = OFFSET_QUERY.matchEntire(query.trim().lowercase()) ?: return null
    val (signText, hoursText, minutesText) = match.destructured
    val hours = hoursText.toInt()
    val minutes = minutesText.ifEmpty { null }?.toInt()
    if (hours > 14 || (minutes != null && minutes >= 60)) return null
    val sign = when (signText) {
        "+" -> 1
        "" -> null
        else -> -1
    }
    return OffsetQuery(sign, hours, minutes)
}

/**
 * Search by place name and by id, case-insensitive, «ё» = «е», space = «_»; a Cyrillic query
 * is also transliterated for the id («бер» → Europe/Berlin). A query that looks like an offset
 * also finds zones with that offset.
 *
 * Order: name starts with the query → query inside the name → only the id matched → only the offset
 * matched (positive offsets first, then negative, then by minutes: +04:00 before +04:30);
 * ties keep the order of [options] (alphabetical in the UI language, as [buildTimeZoneOptions] returns them).
 */
fun searchTimeZones(options: List<TimeZoneOption>, query: String): List<TimeZoneMatch> {
    val q = normalizeForSearch(query.trim())
    if (q.isEmpty()) return emptyList()
    val latin = transliterate(q)
    val offsetQuery = parseOffsetQuery(query)

    data class Ranked(val match: TimeZoneMatch, val rank: Int, val signOrder: Int, val minutes: Int)

    return options.mapNotNull { option ->
        val name = normalizeForSearch(option.name)
        val nameIndex = name.indexOf(q)
        val id = normalizeForSearch(option.id)
        val idMatch = when {
            nameIndex >= 0 -> null
            id.indexOf(q) >= 0 -> id.indexOf(q).let { it until it + q.length }
            latin.isNotEmpty() && latin != q && id.indexOf(latin) >= 0 -> id.indexOf(latin).let { it until it + latin.length }
            else -> null
        }
        val offsetMatch = offsetQuery?.takeIf { it.matches(option.offset.totalSeconds) }?.highlight
        val rank = when {
            nameIndex == 0 -> 0
            nameIndex > 0 -> 1
            idMatch != null -> 2
            offsetMatch != null -> 3
            else -> return@mapNotNull null
        }
        Ranked(
            match = TimeZoneMatch(
                option = option,
                nameMatch = if (nameIndex >= 0) nameIndex until nameIndex + q.length else null,
                idMatch = idMatch,
                offsetMatch = offsetMatch,
            ),
            rank = rank,
            signOrder = if (rank == 3 && option.offset.totalSeconds < 0) 1 else 0,
            minutes = if (rank == 3) abs(option.offset.totalSeconds) % 3600 else 0,
        )
    }
        // Stable sort: equal ranks stay in the input (alphabetical) order
        .sortedWith(compareBy<Ranked>({ it.rank }, { it.signOrder }, { it.minutes }))
        .map { it.match }
}
