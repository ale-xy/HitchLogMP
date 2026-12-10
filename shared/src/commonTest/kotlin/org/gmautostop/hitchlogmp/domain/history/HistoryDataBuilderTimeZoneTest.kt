package org.gmautostop.hitchlogmp.domain.history

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import org.gmautostop.hitchlogmp.loadTimeZoneDatabase
import org.gmautostop.hitchlogmp.domain.model.ChangeType
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordHistoryEntry
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** Edit moments are grouped and shown in the chronicle's zone, not the device zone. */
class HistoryDataBuilderTimeZoneTest {

    init {
        loadTimeZoneDatabase() // before any TimeZone.of below
    }

    // 21:30Z on Jan 15 = 00:30 on Jan 16 in Moscow (UTC+3), 23:30 on Jan 15 in Jerusalem (UTC+2)
    private val entry = HitchLogRecordHistoryEntry(
        historyId = "h1",
        editedAt = Instant.parse("2026-01-15T21:30:00Z"),
        changeType = ChangeType.CREATE,
        time = LocalDateTime(2026, 1, 16, 0, 30),
        type = HitchLogRecordType.LIFT,
        text = ""
    )

    private fun build(zone: TimeZone) = buildLogHistoryData(
        rawData = listOf("r1" to entry),
        timeZone = zone,
        formatDate = { it.toString() },
        formatTime = { it.toString() },
        formatEditedAt = { it.toString() }
    )

    @Test
    fun `given edit just after midnight in Moscow when grouping by date then Moscow date is used`() {
        val data = build(TimeZone.of("Europe/Moscow"))
        assertEquals(LocalDate(2026, 1, 16), data.byTimeGroups.single().date)
        assertEquals("2026-01-16T00:30", data.byTimeGroups.single().entries.single().formattedEditedAt)
    }

    @Test
    fun `given same edit in Jerusalem chronicle when grouping by date then previous day is used`() {
        val data = build(TimeZone.of("Asia/Jerusalem"))
        assertEquals(LocalDate(2026, 1, 15), data.byTimeGroups.single().date)
        assertEquals("2026-01-15T23:30", data.byTimeGroups.single().entries.single().formattedEditedAt)
    }

    @Test
    fun `given record versions when computed in chronicle zone then editedAt is formatted in it`() {
        val versions = computeRecordVersions(
            entries = listOf(entry),
            timeZone = TimeZone.of("Europe/Moscow"),
            formatTime = { it.toString() },
            formatEditedAt = { it.toString() }
        )
        assertEquals("2026-01-16T00:30", versions.single().formattedEditedAt)
    }
}
