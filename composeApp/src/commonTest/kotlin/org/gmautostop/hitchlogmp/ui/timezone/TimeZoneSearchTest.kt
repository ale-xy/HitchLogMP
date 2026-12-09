package org.gmautostop.hitchlogmp.ui.timezone

import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TimeZoneSearchTest {

    private fun zone(id: String, name: String, hours: Int, minutes: Int = 0, hasName: Boolean = true) =
        TimeZoneOption(id, name, UtcOffset(hours = hours, minutes = minutes), hasName)

    private val options = listOf(
        zone("Europe/Moscow", "Москва", 3),
        zone("Europe/Berlin", "Германия", 1),
        zone("Atlantic/Bermuda", "Бермудские Острова", -4),
        zone("Asia/Jerusalem", "Израиль", 2),
        zone("Asia/Kolkata", "Индия", 5, 30),
        zone("Asia/Kamchatka", "Петропавловск-Камчатский", 12),
        zone("Africa/Addis_Ababa", "Эфиопия", 3),
        zone("America/Argentina/Buenos_Aires", "Буэнос-Айрес", -3),
        zone("America/Sao_Paulo", "Сан-Паулу", -3),
        zone("America/New_York", "Нью-Йорк", -5),
        zone("Asia/Kabul", "Афганистан", 4, 30),
        zone("Pacific/Tongatapu", "Тонга", 13),
        zone("Europe/London", "Великобритания", 0),
        zone("Asia/Yekaterinburg", "Екатеринбург", 5),
        zone("Europe/Kirov", "Киров", 3),
        zone("Europe/Astrakhan", "Астрахань", 4),
    )

    private fun ids(query: String) = searchTimeZones(options, query).map { it.option.id }

    // ── text ────────────────────────────────────────────────────────────────

    @Test
    fun `given empty query when searching then nothing`() {
        assertEquals(emptyList(), searchTimeZones(options, "  "))
    }

    @Test
    fun `given бер when searching then name prefix first, then id by transliteration`() {
        // «Бермудские Острова» starts with «бер»; Europe/Berlin matches "ber" in the id only
        assertEquals(listOf("Atlantic/Bermuda", "Europe/Berlin"), ids("бер"))
        val berlin = searchTimeZones(options, "бер").last()
        assertNull(berlin.nameMatch)
        assertEquals(7 until 10, berlin.idMatch) // "europe/[ber]lin"
        assertEquals(0 until 3, searchTimeZones(options, "бер").first().nameMatch)
    }

    @Test
    fun `given query inside name when searching then prefix matches go first`() {
        // «Камчатский» is inside «Петропавловск-Камчатский»; Asia/Kamchatka also matches by id, name wins
        val result = searchTimeZones(options, "кам")
        assertEquals(listOf("Asia/Kamchatka"), result.map { it.option.id })
        assertEquals(14 until 17, result.single().nameMatch)
        assertNull(result.single().idMatch)
    }

    @Test
    fun `given different case and yo when searching then they are ignored`() {
        assertEquals(listOf("Asia/Yekaterinburg"), ids("ЁКАТЕР"))
        assertEquals(listOf("Europe/Moscow"), ids("МОСК"))
    }

    @Test
    fun `given space or underscore when searching ids then they are the same`() {
        assertEquals(listOf("America/New_York"), ids("new york"))
        assertEquals(listOf("America/New_York"), ids("NEW_YORK"))
        assertEquals(listOf("America/Argentina/Buenos_Aires"), ids("buenos aires"))
    }

    @Test
    fun `given id query when searching then id fragment is highlighted`() {
        val match = searchTimeZones(options, "berlin").single()
        assertEquals("Europe/Berlin", match.option.id)
        assertEquals(7 until 13, match.idMatch)
    }

    @Test
    fun `given several name matches when searching then ties are alphabetical`() {
        assertEquals(listOf("Asia/Jerusalem", "Asia/Kolkata"), ids("и").take(2))
    }

    @Test
    fun `given unknown text when searching then nothing`() {
        assertEquals(emptyList(), ids("Зеленоград"))
    }

    // ── offsets ─────────────────────────────────────────────────────────────

    @Test
    fun `given offset-like queries when parsing then sign hours and minutes are read`() {
        assertEquals(OffsetQuery(null, 3, 0), parseOffsetQuery("03"))
        assertEquals(OffsetQuery(null, 3, 0), parseOffsetQuery("3"))
        assertEquals(OffsetQuery(1, 3, 0), parseOffsetQuery("+3"))
        assertEquals(OffsetQuery(-1, 3, 0), parseOffsetQuery("-3"))
        assertEquals(OffsetQuery(-1, 3, 0), parseOffsetQuery("−3"))
        assertEquals(OffsetQuery(1, 3, 0), parseOffsetQuery("+03:00"))
        assertEquals(OffsetQuery(null, 5, 30), parseOffsetQuery("5:30"))
        assertEquals(OffsetQuery(null, 5, 30), parseOffsetQuery("0530"))
        assertEquals(OffsetQuery(1, 3, 0), parseOffsetQuery("UTC+3"))
        assertEquals(OffsetQuery(-1, 4, 0), parseOffsetQuery("gmt-4"))
        assertEquals(OffsetQuery(null, 3, 0), parseOffsetQuery("utc 3"))
        assertEquals(OffsetQuery(1, 3, 0), parseOffsetQuery(" UTC + 03 "))
    }

    @Test
    fun `given text or impossible offsets when parsing then not an offset`() {
        listOf("utc", "+", "бер", "3a", "15", "5:75", "1:2").forEach { assertNull(parseOffsetQuery(it), it) }
    }

    @Test
    fun `given 03 when searching then both plus and minus three, plus first, alphabetical inside`() {
        assertEquals(
            listOf("Europe/Kirov", "Europe/Moscow", "Africa/Addis_Ababa", "America/Argentina/Buenos_Aires", "America/Sao_Paulo"),
            ids("03")
        )
        assertTrue(searchTimeZones(options, "03").all { it.offsetMatch })
    }

    @Test
    fun `given signed offset when searching then only that sign`() {
        assertEquals(listOf("Europe/Kirov", "Europe/Moscow", "Africa/Addis_Ababa"), ids("+3"))
        assertEquals(listOf("America/Argentina/Buenos_Aires", "America/Sao_Paulo"), ids("-3"))
        assertEquals(listOf("Europe/Kirov", "Europe/Moscow", "Africa/Addis_Ababa"), ids("utc+3"))
    }

    @Test
    fun `given hours only when searching then minutes must be zero and hours exact`() {
        // 3 doesn't match 13, and +5 doesn't match +5:30
        assertTrue("Pacific/Tongatapu" !in ids("3"))
        assertEquals(listOf("Pacific/Tongatapu"), ids("13"))
        assertEquals(listOf("Asia/Yekaterinburg", "America/New_York"), ids("5"))
    }

    @Test
    fun `given offset with minutes when searching then exact match`() {
        assertEquals(listOf("Asia/Kolkata"), ids("5:30"))
        assertEquals(listOf("Asia/Kolkata"), ids("0530"))
        assertEquals(listOf("Asia/Kabul"), ids("+4:30"))
    }

    @Test
    fun `given zero when searching then UTC zero zones`() {
        assertEquals(listOf("Europe/London"), ids("0"))
        assertEquals(listOf("Europe/London"), ids("00"))
    }
}
