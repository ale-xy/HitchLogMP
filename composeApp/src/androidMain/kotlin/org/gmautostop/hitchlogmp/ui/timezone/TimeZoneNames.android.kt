package org.gmautostop.hitchlogmp.ui.timezone

import android.icu.util.TimeZone
import android.icu.util.ULocale

actual fun platformTimeZoneNames(): TimeZoneNames = AndroidTimeZoneNames

/** android.icu (API 24+): the generic location name, the same CLDR data as iOS and browsers. */
private object AndroidTimeZoneNames : TimeZoneNames {
    override fun location(zoneId: String, languageTag: String): String? {
        val zone = TimeZone.getTimeZone(zoneId)
        if (zone.id == TimeZone.UNKNOWN_ZONE_ID) return null
        return zone.getDisplayName(false, TimeZone.GENERIC_LOCATION, ULocale.forLanguageTag(languageTag))
            .takeIfLocationName()
    }
}
