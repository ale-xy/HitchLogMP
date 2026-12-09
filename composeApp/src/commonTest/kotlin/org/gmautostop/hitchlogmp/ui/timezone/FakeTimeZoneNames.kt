package org.gmautostop.hitchlogmp.ui.timezone

/**
 * Stand-in for the CLDR "ru" collation of the platforms: Cyrillic before other scripts,
 * case ignored, «ё» next to «е».
 */
internal val fakeRussianCollator: Comparator<String> =
    compareBy<String> { name -> name.firstOrNull()?.let { it in 'А'..'я' || it == 'Ё' || it == 'ё' } != true }
        .thenBy { name -> name.lowercase().replace('ё', 'е') }

/** Names from a map; the collator is [collator] for every language. Records the requested languages. */
internal class FakeTimeZoneNames(
    private val names: Map<String, String>,
    private val collator: Comparator<String> = fakeRussianCollator,
) : TimeZoneNames {
    val languages = mutableListOf<String>()
    val collatorLanguages = mutableListOf<String>()

    override fun location(zoneId: String, languageTag: String): String? {
        languages += languageTag
        return names[zoneId]
    }

    override fun collator(languageTag: String): Comparator<String> {
        collatorLanguages += languageTag
        return collator
    }
}
