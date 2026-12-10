package org.gmautostop.hitchlogmp.data

import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import org.gmautostop.hitchlogmp.loadTimeZoneDatabase
import org.gmautostop.hitchlogmp.domain.logic.chronicleTimeZone
import org.gmautostop.hitchlogmp.domain.model.ChangeType
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordHistoryEntry
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/**
 * Firestore keeps moments (Timestamp); the domain shows them as wall-clock time in the chronicle's zone.
 * All zones are explicit, so the tests don't depend on the zone of the machine running them.
 * January dates: Moscow UTC+3, Jerusalem UTC+2.
 */
class FirestoreTimeZoneMappingTest {

    init {
        loadTimeZoneDatabase() // before the zone properties below
    }

    private val moscow = TimeZone.of("Europe/Moscow")
    private val jerusalem = TimeZone.of("Asia/Jerusalem")

    // 2026-01-15T21:30:00Z
    private val storedMoment = Timestamp(Instant.parse("2026-01-15T21:30:00Z").epochSeconds, 0)

    @Test
    fun `given stored moment near midnight when shown in Moscow then it is already the next day`() {
        val record = FirestoreHitchLogRecord(id = "r1", timestamp = storedMoment, type = HitchLogRecordType.LIFT)
        assertEquals(LocalDateTime(2026, 1, 16, 0, 30), record.toHitchLogRecord(moscow).time)
    }

    @Test
    fun `given same stored moment when shown in Jerusalem or UTC then it is still the previous day`() {
        val record = FirestoreHitchLogRecord(id = "r1", timestamp = storedMoment)
        assertEquals(LocalDateTime(2026, 1, 15, 23, 30), record.toHitchLogRecord(jerusalem).time)
        assertEquals(LocalDateTime(2026, 1, 15, 21, 30), record.toHitchLogRecord(TimeZone.UTC).time)
    }

    @Test
    fun `given time entered in chronicle zone when stored then moment is converted by chronicle zone`() {
        val entered = HitchLogRecord(id = "r1", time = LocalDateTime(2026, 1, 16, 0, 30))
        assertEquals(storedMoment, FirestoreHitchLogRecord(entered, moscow).timestamp)
        // The same wall-clock time in Jerusalem is an hour later as a moment
        assertEquals(storedMoment.seconds + 3600, FirestoreHitchLogRecord(entered, jerusalem).timestamp.seconds)
    }

    @Test
    fun `given record when round-tripped in the same zone then time is unchanged`() {
        val entered = HitchLogRecord(id = "r1", time = LocalDateTime(2026, 1, 16, 0, 30), type = HitchLogRecordType.CHECKPOINT, text = "КП 1")
        assertEquals(entered, FirestoreHitchLogRecord(entered, moscow).toHitchLogRecord(moscow))
    }

    @Test
    fun `given history entry when shown in chronicle zone then record time uses it and editedAt stays a moment`() {
        val entry = FirestoreHitchLogRecordHistoryEntry(
            historyId = "h1",
            editedAt = storedMoment,
            changeType = ChangeType.CREATE.name,
            timestamp = storedMoment,
            type = HitchLogRecordType.LIFT,
            text = ""
        )
        val shown = entry.toHitchLogRecordHistoryEntry(moscow)
        assertEquals(LocalDateTime(2026, 1, 16, 0, 30), shown.time)
        assertEquals(Instant.parse("2026-01-15T21:30:00Z"), shown.editedAt)
        assertEquals(LocalDateTime(2026, 1, 15, 23, 30), entry.toHitchLogRecordHistoryEntry(jerusalem).time)
    }

    @Test
    fun `given domain history entry when stored then record time is converted by chronicle zone`() {
        val entry = HitchLogRecordHistoryEntry(
            historyId = "h1",
            editedAt = Instant.parse("2026-01-15T21:30:00Z"),
            changeType = ChangeType.UPDATE,
            time = LocalDateTime(2026, 1, 16, 0, 30),
            type = HitchLogRecordType.LIFT,
            text = ""
        )
        assertEquals(storedMoment, FirestoreHitchLogRecordHistoryEntry(entry, moscow).timestamp)
    }

    @Test
    fun `given log without zone field when resolving chronicle zone then device zone is used`() {
        assertEquals(TimeZone.currentSystemDefault(), HitchLog(name = "old").chronicleTimeZone)
        assertEquals(moscow, HitchLog(name = "race", timeZone = "Europe/Moscow").chronicleTimeZone)
    }
}
