package org.gmautostop.hitchlogmp.ui.timezone

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSLocale
import platform.Foundation.NSMakeRange
import platform.Foundation.NSString
import platform.Foundation.NSTimeZone
import platform.Foundation.NSTimeZoneNameStyle
import platform.Foundation.compare
import platform.Foundation.create
import platform.Foundation.localeWithLocaleIdentifier
import platform.Foundation.localizedName
import platform.Foundation.timeZoneWithName
import kotlin.concurrent.AtomicReference

actual fun platformTimeZoneNames(): TimeZoneNames = IosTimeZoneNames

/** NSTimeZone shortGeneric name ("Москва", "Германия"); generic/longGeneric would give "Центральная Европа". */
private object IosTimeZoneNames : TimeZoneNames {
    private val collators = AtomicReference<Map<String, Comparator<String>>>(emptyMap())

    override fun location(zoneId: String, languageTag: String): String? {
        val zone = NSTimeZone.timeZoneWithName(zoneId) ?: return null
        return zone.localizedName(
            NSTimeZoneNameStyle.NSTimeZoneNameStyleShortGeneric,
            NSLocale.localeWithLocaleIdentifier(languageTag)
        ).takeIfLocationName()
    }

    override fun collator(languageTag: String): Comparator<String> {
        collators.value[languageTag]?.let { return it }
        val comparator = localeComparator(NSLocale.localeWithLocaleIdentifier(languageTag))
        collators.value = collators.value + (languageTag to comparator)
        return comparator
    }
}

/** NSString compare with a locale: the locale's collation, like localizedCompare but not tied to the device. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun localeComparator(locale: NSLocale): Comparator<String> = Comparator { a, b ->
    val left = NSString.create(string = a)
    left.compare(b, options = 0uL, range = NSMakeRange(0uL, left.length), locale = locale).toInt()
}
