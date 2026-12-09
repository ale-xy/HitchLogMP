package org.gmautostop.hitchlogmp.ui.timezone

import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Names come from a fake, offsets from a fixed winter moment: results don't depend on the machine. */
class TimeZoneOptionsTest {

    private class FakeTimeZoneNames(private val names: Map<String, String>) : TimeZoneNames {
        val languages = mutableListOf<String>()
        override fun location(zoneId: String, languageTag: String): String? {
            languages += languageTag
            return names[zoneId]
        }
    }

    private val names = FakeTimeZoneNames(
        mapOf(
            "Europe/Moscow" to "Москва",
            "Europe/Berlin" to "Германия",
            "Asia/Jerusalem" to "Израиль",
            "Asia/Kolkata" to "Индия",
            "Asia/Calcutta" to "Индия",
            "America/New_York" to "Нью-Йорк",
            "US/Eastern" to "Нью-Йорк",
            // ICU without a translation returns the city from the id
            "America/Santiago" to "Santiago",
        )
    )

    // January: no DST in Europe/Moscow, Berlin +1, Jerusalem +2, New York -5
    private val now = Instant.parse("2026-01-15T12:00:00Z")

    private fun build(ids: Collection<String>, selectedId: String? = null, preferredIds: List<String> = emptyList()) =
        buildTimeZoneOptions(ids, names, "ru", now, selectedId, preferredIds)

    // ── isPlaceZoneId / fallbackZoneName ────────────────────────────────────

    @Test
    fun `given region-city ids when checking then they are places`() {
        listOf("Europe/Moscow", "America/Argentina/Buenos_Aires", "Antarctica/Troll", "Indian/Maldives", "Arctic/Longyearbyen")
            .forEach { assertTrue(isPlaceZoneId(it), it) }
    }

    @Test
    fun `given legacy aliases when checking then they are not places`() {
        listOf("ACT", "AET", "US/Eastern", "Etc/GMT+3", "SystemV/EST5", "UTC", "GMT", "Canada/Pacific", "Europe")
            .forEach { assertFalse(isPlaceZoneId(it), it) }
    }

    @Test
    fun `given zone without platform name when naming then last part of id without underscores is used`() {
        assertEquals("Buenos Aires", fallbackZoneName("America/Argentina/Buenos_Aires"))
        assertEquals("Buenos Aires", names.nameOf("America/Argentina/Buenos_Aires", "ru"))
        assertEquals("Москва", names.nameOf("Europe/Moscow", "ru"))
    }

    // ── buildTimeZoneOptions ────────────────────────────────────────────────

    @Test
    fun `given all kinds of ids when building options then only places are kept, sorted by name`() {
        val options = build(listOf("ACT", "US/Eastern", "Etc/GMT+3", "Europe/Moscow", "Europe/Berlin", "America/New_York"))
        assertEquals(listOf("Europe/Berlin", "Europe/Moscow", "America/New_York"), options.map { it.id })
        assertEquals(listOf("Германия", "Москва", "Нью-Йорк"), options.map { it.name })
    }

    @Test
    fun `given zones without platform name when building options then they go after named ones`() {
        // The fake has no name for Asia/Tokyo
        val options = build(listOf("Asia/Tokyo", "America/Santiago", "Europe/Moscow", "Asia/Jerusalem"))
        assertEquals(listOf("Израиль", "Москва", "Santiago", "Tokyo"), options.map { it.name })
    }

    @Test
    fun `given options when building then current offsets are computed`() {
        val options = build(listOf("Europe/Moscow", "America/New_York")).associateBy { it.id }
        assertEquals(UtcOffset(hours = 3), options.getValue("Europe/Moscow").offset)
        assertEquals("UTC+03:00", options.getValue("Europe/Moscow").offsetText)
        assertEquals("UTC-05:00", options.getValue("America/New_York").offsetText)
    }

    @Test
    fun `given aliases of one place when building options then they collapse to one`() {
        val options = build(listOf("Asia/Kolkata", "Asia/Calcutta"))
        assertEquals(listOf("Asia/Calcutta"), options.map { it.id })
    }

    @Test
    fun `given selected zone among aliases when building options then the selected one is kept`() {
        val options = build(listOf("Asia/Calcutta", "Asia/Kolkata"), selectedId = "Asia/Kolkata")
        assertEquals(listOf("Asia/Kolkata"), options.map { it.id })
    }

    @Test
    fun `given preferred zone among aliases when building options then it is kept`() {
        val options = build(listOf("Asia/Calcutta", "Asia/Kolkata"), preferredIds = listOf("Asia/Kolkata"))
        assertEquals(listOf("Asia/Kolkata"), options.map { it.id })
    }

    @Test
    fun `given same name with different offset when building options then both stay`() {
        val names = FakeTimeZoneNames(mapOf("Europe/Moscow" to "Россия", "Asia/Yekaterinburg" to "Россия"))
        val options = buildTimeZoneOptions(listOf("Europe/Moscow", "Asia/Yekaterinburg"), names, "ru", now)
        assertEquals(2, options.size)
    }

    @Test
    fun `given selected zone that is not a place when building options then it is still offered`() {
        val options = build(listOf("UTC", "Europe/Moscow"), selectedId = "UTC")
        assertEquals(setOf("UTC", "Europe/Moscow"), options.map { it.id }.toSet())
    }

    @Test
    fun `given language tag when building options then names are asked in that language`() {
        val names = FakeTimeZoneNames(mapOf("Europe/Moscow" to "Moscow"))
        buildTimeZoneOptions(listOf("Europe/Moscow"), names, "en", now)
        assertEquals(listOf("en"), names.languages.distinct())
    }

    @Test
    fun `given real zone database when building options then legacy aliases are gone and Moscow is there`() {
        val options = buildTimeZoneOptions(TimeZone.availableZoneIds, names, "ru", now)
        assertTrue(options.any { it.id == "Europe/Moscow" })
        assertTrue(options.all { isPlaceZoneId(it.id) })
    }

    // ── filterTimeZoneOptions ───────────────────────────────────────────────

    private val options = build(listOf("Europe/Moscow", "Europe/Berlin", "Asia/Jerusalem", "America/New_York"))

    @Test
    fun `given empty query when filtering then selected zone is first and others follow`() {
        val result = filterTimeZoneOptions(options, "  ", selectedId = "Europe/Moscow")
        assertEquals("Europe/Moscow", result.first().id)
        assertEquals(options.size, result.size)
    }

    @Test
    fun `given russian name query when filtering then match is case-insensitive`() {
        assertEquals(listOf("Europe/Berlin"), filterTimeZoneOptions(options, "герм", null).map { it.id })
        assertEquals(listOf("Europe/Moscow"), filterTimeZoneOptions(options, "МОСК", null).map { it.id })
    }

    @Test
    fun `given id query when filtering then it matches the id`() {
        assertEquals(listOf("Europe/Berlin"), filterTimeZoneOptions(options, "berlin", null).map { it.id })
        assertEquals(listOf("Europe/Berlin", "Europe/Moscow"), filterTimeZoneOptions(options, "europe/", null).map { it.id })
    }

    @Test
    fun `given query with space when filtering then it matches underscore in id`() {
        assertEquals(listOf("America/New_York"), filterTimeZoneOptions(options, "new york", null).map { it.id })
    }

    @Test
    fun `given query without matches when filtering then result is empty`() {
        assertEquals(emptyList(), filterTimeZoneOptions(options, "Токио", null))
    }

    // ── labels ──────────────────────────────────────────────────────────────

    @Test
    fun `given chronicle zone when formatting labels then short and full forms are produced`() {
        val moscow = TimeZone.of("Europe/Moscow")
        assertEquals("Москва, UTC+03:00", formatTimeZoneShort(moscow, names, "ru", now))
        assertEquals("Москва (Europe/Moscow, UTC+03:00)", formatTimeZoneFull(moscow, names, "ru", now))
        assertEquals("UTC (UTC, UTC)", formatTimeZoneFull(TimeZone.UTC, names, "ru", now))
    }
}
