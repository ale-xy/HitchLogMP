package org.gmautostop.hitchlogmp.domain.logic

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/**
 * Every zone is passed explicitly, so the results don't depend on the zone of the machine running the tests.
 * January dates: Moscow is UTC+3, Jerusalem UTC+2 (no DST in winter).
 */
class ChronicleTimeZoneTest {

    private val moscow = TimeZone.of("Europe/Moscow")
    private val jerusalem = TimeZone.of("Asia/Jerusalem")

    private fun utc(iso: String) = Instant.parse(iso)

    // ── timeZoneOrDevice / deviceTimeZoneId ─────────────────────────────────

    @Test
    fun `given old chronicle without zone when resolving then device zone is used`() {
        assertEquals(jerusalem, timeZoneOrDevice(null, device = jerusalem))
        assertEquals(TimeZone.UTC, timeZoneOrDevice(null, device = TimeZone.UTC))
    }

    @Test
    fun `given blank or unknown zone id when resolving then device zone is used`() {
        assertEquals(jerusalem, timeZoneOrDevice("", device = jerusalem))
        assertEquals(jerusalem, timeZoneOrDevice("Mars/Olympus_Mons", device = jerusalem))
    }

    @Test
    fun `given chronicle zone when resolving then it wins over device zone`() {
        assertEquals(MOSCOW_TIME_ZONE_ID, timeZoneOrDevice(MOSCOW_TIME_ZONE_ID, device = jerusalem).id)
        assertEquals("Asia/Jerusalem", timeZoneOrDevice("Asia/Jerusalem", device = TimeZone.UTC).id)
    }

    @Test
    fun `given device zone when taking id for a new chronicle then its IANA id is stored`() {
        assertEquals("Asia/Jerusalem", deviceTimeZoneId(jerusalem))
        assertEquals("UTC", deviceTimeZoneId(TimeZone.UTC))
    }

    // ── searchTimeZoneIds ───────────────────────────────────────────────────

    private val zones = listOf("Europe/Moscow", "America/New_York", "Asia/Jerusalem", "Europe/Berlin", "UTC")

    @Test
    fun `given empty query when searching zones then all are returned sorted`() {
        assertEquals(zones.sorted(), searchTimeZoneIds("  ", zones))
    }

    @Test
    fun `given query when searching zones then match is case-insensitive substring`() {
        assertEquals(listOf("Europe/Moscow"), searchTimeZoneIds("moscow", zones))
        assertEquals(listOf("Europe/Berlin", "Europe/Moscow"), searchTimeZoneIds("EUROPE", zones))
    }

    @Test
    fun `given query with space when searching zones then it matches underscore`() {
        assertEquals(listOf("America/New_York"), searchTimeZoneIds("new york", zones))
    }

    @Test
    fun `given query without matches when searching zones then result is empty`() {
        assertEquals(emptyList(), searchTimeZoneIds("Tokyo", zones))
    }

    @Test
    fun `given real zone database when searching Moscow then it is available`() {
        assertEquals(listOf(MOSCOW_TIME_ZONE_ID), searchTimeZoneIds("Europe/Moscow"))
    }

    // ── storedInstantFor (getNextTime) ──────────────────────────────────────

    @Test
    fun `given no records when storing in chronicle zone then entered local time is converted by that zone`() {
        val entered = LocalDateTime(2026, 1, 16, 0, 0)
        assertEquals(utc("2026-01-15T21:00:00Z"), storedInstantFor(entered, emptyList(), moscow))
        assertEquals(utc("2026-01-15T22:00:00Z"), storedInstantFor(entered, emptyList(), jerusalem))
    }

    @Test
    fun `given records in the minute just after midnight when storing then one second after the latest`() {
        // 00:00 Moscow on Jan 16 = 21:00Z on Jan 15: the date changes between local and UTC
        val entered = LocalDateTime(2026, 1, 16, 0, 0)
        val existing = listOf(utc("2026-01-15T21:00:00Z"), utc("2026-01-15T21:00:01Z"))
        assertEquals(utc("2026-01-15T21:00:02Z"), storedInstantFor(entered, existing, moscow))
    }

    @Test
    fun `given same records but another chronicle zone when storing then they are in another minute`() {
        // In Jerusalem 00:00 on Jan 16 is 22:00Z: the 21:00Z records are an hour earlier, not in this minute
        val entered = LocalDateTime(2026, 1, 16, 0, 0)
        val existing = listOf(utc("2026-01-15T21:00:00Z"), utc("2026-01-15T21:00:01Z"))
        assertEquals(utc("2026-01-15T22:00:00Z"), storedInstantFor(entered, existing, jerusalem))
    }

    @Test
    fun `given record at 23 59 59 of previous day when storing at midnight then it is ignored`() {
        val entered = LocalDateTime(2026, 1, 16, 0, 0)
        val existing = listOf(LocalDateTime(2026, 1, 15, 23, 59, 59).toInstant(moscow))
        assertEquals(entered.toInstant(moscow), storedInstantFor(entered, existing, moscow))
    }

    @Test
    fun `given stored moments when the zone changes then the moments stay and only local time moves`() {
        val stored = storedInstantFor(LocalDateTime(2026, 1, 15, 23, 30), emptyList(), moscow)
        assertEquals(utc("2026-01-15T20:30:00Z"), stored)
        // Shown in Jerusalem the same moment is an hour earlier
        assertEquals(LocalDateTime(2026, 1, 15, 22, 30), stored.toLocalDateTime(jerusalem))
    }
}
