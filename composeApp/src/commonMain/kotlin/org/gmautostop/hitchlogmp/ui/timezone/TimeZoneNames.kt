package org.gmautostop.hitchlogmp.ui.timezone

/**
 * Human-readable zone names from the platform (CLDR/ICU data on Android, iOS and browsers).
 */
interface TimeZoneNames {
    /**
     * The zone's location name in [languageTag]: a city for countries with several zones
     * ("Москва", "Екатеринбург", "Нью-Йорк"), the country for countries with one zone
     * ("Германия", "Израиль"). Null if the platform doesn't know a name for the zone.
     */
    fun location(zoneId: String, languageTag: String): String?

    /**
     * Alphabetical order of [languageTag] (CLDR collation): case, «ё»/«е» and the like are handled
     * by the language's rules, and the language's own script goes before other scripts.
     * Implementations cache one collator per language.
     */
    fun collator(languageTag: String): Comparator<String>
}

/**
 * Platform implementation: Android — android.icu generic location name and Collator, iOS — NSTimeZone
 * shortGeneric name and NSString locale compare, JS — Intl.DateTimeFormat shortGeneric name and Intl.Collator.
 */
expect fun platformTimeZoneNames(): TimeZoneNames

/**
 * Platforms fall back to an offset ("GMT+3") when they have no location name for a zone;
 * that is not a name, the caller's own fallback reads better.
 */
internal fun String?.takeIfLocationName(): String? =
    this?.trim()?.takeUnless { it.isEmpty() || it.startsWith("GMT") || it.startsWith("UTC") }
