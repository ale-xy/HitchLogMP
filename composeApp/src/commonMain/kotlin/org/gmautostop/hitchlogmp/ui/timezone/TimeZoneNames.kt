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
}

/**
 * Platform implementation: Android — android.icu generic location name, iOS — NSTimeZone
 * shortGeneric name, JS — Intl.DateTimeFormat shortGeneric name.
 */
expect fun platformTimeZoneNames(): TimeZoneNames

/**
 * Platforms fall back to an offset ("GMT+3") when they have no location name for a zone;
 * that is not a name, the caller's own fallback reads better.
 */
internal fun String?.takeIfLocationName(): String? =
    this?.trim()?.takeUnless { it.isEmpty() || it.startsWith("GMT") || it.startsWith("UTC") }
