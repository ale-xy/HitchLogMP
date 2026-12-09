package org.gmautostop.hitchlogmp.ui.timezone

import android.icu.text.Collator
import android.icu.util.TimeZone
import android.icu.util.ULocale
import java.util.concurrent.ConcurrentHashMap

actual fun platformTimeZoneNames(): TimeZoneNames = AndroidTimeZoneNames

/** android.icu (API 24+): the generic location name, the same CLDR data as iOS and browsers. */
private object AndroidTimeZoneNames : TimeZoneNames {
    private val collators = ConcurrentHashMap<String, Comparator<String>>()

    override fun location(zoneId: String, languageTag: String): String? {
        val zone = TimeZone.getTimeZone(zoneId)
        if (zone.id == TimeZone.UNKNOWN_ZONE_ID) return null
        return zone.getDisplayName(false, TimeZone.GENERIC_LOCATION, ULocale.forLanguageTag(languageTag))
            .takeIfLocationName()
    }

    override fun collator(languageTag: String): Comparator<String> =
        collators.getOrPut(languageTag) {
            // A frozen ICU collator is immutable and safe to share between threads
            val collator = Collator.getInstance(ULocale.forLanguageTag(languageTag)).freeze()
            Comparator { a, b -> collator.compare(a, b) }
        }
}
