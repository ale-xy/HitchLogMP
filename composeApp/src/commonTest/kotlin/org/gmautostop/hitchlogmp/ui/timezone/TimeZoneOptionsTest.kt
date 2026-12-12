package org.gmautostop.hitchlogmp.ui.timezone

import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import org.gmautostop.hitchlogmp.loadTimeZoneDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Names and collation come from a fake, offsets from a fixed winter moment: results don't depend on the machine. */
class TimeZoneOptionsTest {
    init {
        loadTimeZoneDatabase() // before any TimeZone.of below (on JS the zones come from js-joda)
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

    @Test
    fun `given all kinds of ids when building options then only places are kept, sorted by name`() {
        val options = build(listOf("ACT", "US/Eastern", "Etc/GMT+3", "Europe/Moscow", "Europe/Berlin", "America/New_York"))
        assertEquals(listOf("Europe/Berlin", "Europe/Moscow", "America/New_York"), options.map { it.id })
        assertEquals(listOf("Германия", "Москва", "Нью-Йорк"), options.map { it.name })
    }

    @Test
    fun `given untranslated names when building options then the collator puts them after translated ones`() {
        // The fake has no name for Asia/Tokyo; Santiago is "untranslated" like ICU's Coyhaique
        val options = build(listOf("Asia/Tokyo", "America/Santiago", "Europe/Moscow", "Asia/Jerusalem"))
        assertEquals(listOf("Израиль", "Москва", "Santiago", "Tokyo"), options.map { it.name })
    }

    @Test
    fun `given a collator when building options then the order is the collator's`() {
        val ids = listOf("America/Santiago", "Europe/Moscow", "Asia/Jerusalem")
        // Plain code point order puts Latin before Cyrillic: the order comes from the collator, not from the code
        val byCodePoint = FakeTimeZoneNames(names.namesOf(ids), collator = naturalOrder())
        assertEquals(
            listOf("Santiago", "Израиль", "Москва"),
            buildTimeZoneOptions(ids, byCodePoint, "ru", now).map { it.name }
        )
        assertEquals(listOf("ru"), byCodePoint.collatorLanguages)
    }

    private fun FakeTimeZoneNames.namesOf(ids: List<String>) = ids.associateWith { location(it, "ru")!! }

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

    @Test
    fun `given zones of several regions when grouping then regions follow the design order`() {
        val groups = groupTimeZoneOptions(
            build(listOf("America/New_York", "Indian/Maldives", "Asia/Jerusalem", "Europe/Moscow", "Antarctica/Troll", "Europe/Berlin"))
        )
        assertEquals(
            listOf(TimeZoneRegion.EUROPE, TimeZoneRegion.ASIA, TimeZoneRegion.AMERICA, TimeZoneRegion.INDIAN, TimeZoneRegion.ANTARCTICA),
            groups.map { it.region }
        )
        assertEquals(listOf("Германия", "Москва"), groups.first().options.map { it.name })
    }

    @Test
    fun `given zone without translation when grouping then it is last in its region`() {
        val group = groupTimeZoneOptions(build(listOf("America/Santiago", "America/New_York"))).single()
        assertEquals(listOf("Нью-Йорк", "Santiago"), group.options.map { it.name })
    }

    @Test
    fun `given zone outside the regions when grouping then it is left out`() {
        val groups = groupTimeZoneOptions(build(listOf("UTC", "Europe/Moscow"), selectedId = "UTC"))
        assertEquals(listOf("Europe/Moscow"), groups.flatMap { it.options }.map { it.id })
    }

    private fun option(id: String) = timeZoneOptionOf(id, names, "ru", now)!!
    private val moscow get() = option("Europe/Moscow")
    private val berlin get() = option("Europe/Berlin")
    private val jerusalem get() = option("Asia/Jerusalem")

    @Test
    fun `given device not in Moscow and device zone selected when listing quick choices then device and Moscow rows`() {
        assertEquals(
            listOf(QuickChoiceKind.DEVICE, QuickChoiceKind.MOSCOW),
            quickChoices(selected = berlin, device = berlin, moscow = moscow).map { it.kind }
        )
    }

    @Test
    fun `given device in Moscow when listing quick choices then one Moscow device row`() {
        assertEquals(
            listOf(QuickChoiceKind.MOSCOW_DEVICE),
            quickChoices(selected = moscow, device = moscow, moscow = moscow).map { it.kind }
        )
    }

    @Test
    fun `given rare zone selected when listing quick choices then it comes first`() {
        val choices = quickChoices(selected = jerusalem, device = berlin, moscow = moscow)
        assertEquals(listOf(QuickChoiceKind.SELECTED, QuickChoiceKind.DEVICE, QuickChoiceKind.MOSCOW), choices.map { it.kind })
        assertEquals("Asia/Jerusalem", choices.first().option.id)
        assertEquals(
            listOf(QuickChoiceKind.SELECTED, QuickChoiceKind.MOSCOW_DEVICE),
            quickChoices(selected = jerusalem, device = moscow, moscow = moscow).map { it.kind }
        )
    }

    @Test
    fun `given chronicle zone when formatting labels then both use the ascii minus`() {
        val moscow = TimeZone.of("Europe/Moscow")
        val newYork = TimeZone.of("America/New_York")
        assertEquals("Москва, UTC+03:00", formatTimeZoneShort(moscow, names, "ru", now))
        assertEquals("Нью-Йорк, UTC-05:00", formatTimeZoneShort(newYork, names, "ru", now))
        assertEquals("Москва (Europe/Moscow, UTC+03:00)", formatTimeZoneFull(moscow, names, "ru", now))
        assertEquals("Нью-Йорк (America/New_York, UTC-05:00)", formatTimeZoneFull(newYork, names, "ru", now))
        assertEquals("UTC (UTC, UTC)", formatTimeZoneFull(TimeZone.UTC, names, "ru", now))
    }

    @Test
    fun `given offsets when formatting for display then zero and half hours are padded`() {
        assertEquals("UTC+00:00", formatUtcOffsetDisplay(UtcOffset(hours = 0)))
        assertEquals("UTC+05:30", formatUtcOffsetDisplay(UtcOffset(hours = 5, minutes = 30)))
        assertEquals("UTC-03:30", formatUtcOffsetDisplay(UtcOffset(hours = -3, minutes = -30)))
    }

    @Test
    fun `given offsets when formatting for export then zero is plain UTC and the rest as on screen`() {
        assertEquals("UTC", formatUtcOffset(UtcOffset(hours = 0)))
        assertEquals("UTC+05:30", formatUtcOffset(UtcOffset(hours = 5, minutes = 30)))
        assertEquals("UTC-04:00", formatUtcOffset(UtcOffset(hours = -4)))
    }

    @Test
    fun `given offset when formatting clock then wall time wraps around midnight`() {
        val at = Instant.parse("2026-01-15T22:32:10Z")
        assertEquals("01:32", formatZoneClock(UtcOffset(hours = 3), at))
        assertEquals("17:32", formatZoneClock(UtcOffset(hours = -5), at))
        assertEquals("04:02", formatZoneClock(UtcOffset(hours = 5, minutes = 30), at))
    }
}
