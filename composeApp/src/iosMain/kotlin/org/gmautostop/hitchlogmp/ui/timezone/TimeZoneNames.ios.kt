package org.gmautostop.hitchlogmp.ui.timezone

import platform.Foundation.NSLocale
import platform.Foundation.NSTimeZone
import platform.Foundation.NSTimeZoneNameStyle
import platform.Foundation.localeWithLocaleIdentifier
import platform.Foundation.timeZoneWithName

actual fun platformTimeZoneNames(): TimeZoneNames = IosTimeZoneNames

/** NSTimeZone shortGeneric name ("Москва", "Германия"); generic/longGeneric would give "Центральная Европа". */
private object IosTimeZoneNames : TimeZoneNames {
    override fun location(zoneId: String, languageTag: String): String? {
        val zone = NSTimeZone.timeZoneWithName(zoneId) ?: return null
        return zone.localizedName(
            NSTimeZoneNameStyle.NSTimeZoneNameStyleShortGeneric,
            NSLocale.localeWithLocaleIdentifier(languageTag)
        ).takeIfLocationName()
    }
}
