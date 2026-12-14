package org.gmautostop.hitchlogmp.console.chronicles

import kotlinx.datetime.LocalDateTime
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChronicleSummaryTest {
    private fun record(type: HitchLogRecordType, hour: Int, minute: Int, deleted: Boolean = false, edited: Boolean = false) =
        HitchLogRecord(time = LocalDateTime(2026, 4, 19, hour, minute), type = type, deleted = deleted, edited = edited)

    @Test
    fun `counts only active records and all history edits`() {
        val summary = summarizeRecords(
            listOf(record(HitchLogRecordType.START, 8, 0), record(HitchLogRecordType.LIFT, 8, 30, edited = true), record(HitchLogRecordType.LIFT, 8, 31, deleted = true, edited = true)),
            historyCount = 3,
        )
        assertEquals(2, summary.recordCount)
        assertEquals(3, summary.editCount)
        assertNull(summary.state)
    }

    @Test
    fun `shows finish and retire time in chronicle wall clock`() {
        assertEquals("финиш 15:48", summarizeRecords(listOf(record(HitchLogRecordType.FINISH, 15, 48))).state)
        assertEquals("сход 11:30", summarizeRecords(listOf(record(HitchLogRecordType.RETIRE, 11, 30))).state)
    }

    @Test
    fun `finish takes precedence over retire`() {
        assertEquals("финиш 15:48", summarizeRecords(listOf(record(HitchLogRecordType.RETIRE, 10, 0), record(HitchLogRecordType.FINISH, 15, 48))).state)
    }

    @Test
    fun `ignores deleted finish and retire records`() {
        assertNull(summarizeRecords(listOf(record(HitchLogRecordType.FINISH, 15, 48, deleted = true))).state)
    }
}
