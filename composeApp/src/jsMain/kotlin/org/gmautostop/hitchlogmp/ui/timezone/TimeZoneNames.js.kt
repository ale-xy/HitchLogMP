package org.gmautostop.hitchlogmp.ui.timezone

actual fun platformTimeZoneNames(): TimeZoneNames = JsTimeZoneNames

/** Intl.DateTimeFormat with timeZoneName "shortGeneric" ("Москва", "Германия"); Intl.Collator for the order. */
private object JsTimeZoneNames : TimeZoneNames {
    private val collators = mutableMapOf<String, Comparator<String>>()

    override fun location(zoneId: String, languageTag: String): String? =
        try {
            intlLocationName(zoneId, languageTag).takeIfLocationName()
        } catch (e: Throwable) {
            // Unknown zone id or a browser without "shortGeneric"
            null
        }

    override fun collator(languageTag: String): Comparator<String> =
        collators.getOrPut(languageTag) {
            val collator = intlCollator(languageTag)
            Comparator { a, b -> (collator.compare(a, b) as Number).toInt() }
        }
}

@Suppress("UNUSED_PARAMETER")
private fun intlCollator(languageTag: String): dynamic = js("new Intl.Collator(languageTag)")

@Suppress("UNUSED_PARAMETER")
private fun intlLocationName(zoneId: String, languageTag: String): String? = js(
    """
    (function () {
        var parts = new Intl.DateTimeFormat(languageTag, { timeZone: zoneId, timeZoneName: "shortGeneric" })
            .formatToParts(new Date());
        for (var i = 0; i < parts.length; i++) {
            if (parts[i].type === "timeZoneName") return parts[i].value;
        }
        return null;
    })()
    """
) as String?
