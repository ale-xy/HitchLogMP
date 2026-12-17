package org.gmautostop.hitchlogmp.data

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.gmautostop.hitchlogmp.domain.model.ChangeType
import org.gmautostop.hitchlogmp.domain.model.CheckpointMark
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordHistoryEntry
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.displayText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class FirestoreRaceRecordMappingTest {
    private val time = LocalDateTime(2026, 12, 15, 13, 0)
    private val mark = CheckpointMark(
        participantId = "crew-42",
        rawNumber = "42А",
        date = LocalDate(2026, 12, 15),
        time = LocalTime(12, 30),
        restUsed = 90,
        restParts = 2,
        crewNumber = "42",
    )

    @Test
    fun oldFirestoreDataKeepsTextWithoutInventingStructuredReferences() {
        val legacyRecord = Json.decodeFromString(
            FirestoreHitchLogRecord.serializer(),
            """{"id":"old","type":"CHECKPOINT","text":"КП 1"}""",
        ).toHitchLogRecord(TimeZone.UTC)
        assertEquals(HitchLogRecord("old", legacyRecord.time, HitchLogRecordType.CHECKPOINT, "КП 1"), legacyRecord)
    }

    @Test
    fun newFieldsSurviveRecordAndHistoryMapping() {
        val atCheckpoint = HitchLogRecord(
            id = "checkpoint-record",
            time = time,
            type = HitchLogRecordType.CHECKPOINT,
            text = "Марка частично стёрта",
            checkpointId = "checkpoint-1",
            checkpointCode = "1А",
            checkpointDescription = "Мост",
            marks = listOf(mark, CheckpointMark(rawNumber = "99?")),
        )
        val meet = HitchLogRecord(time = time, type = HitchLogRecordType.MEET, meetRawNumber = "99?")
        val linkedMeet = meet.copy(meetParticipantId = "crew-2", meetNumber = "2", meetNames = "Анна\nБорис")
        val checkpointFinish = atCheckpoint.copy(type = HitchLogRecordType.FINISH, checkpointCode = "Ф")
        val conditionFinish = HitchLogRecord(time = time, type = HitchLogRecordType.FINISH, finishCondition = "До 20:00")
        val checkpointDetails = "№42 · 2026-12-15 · 12:30 · 1:30 · 2\n№99?\nМарка частично стёрта"
        val cases = listOf(
            atCheckpoint to "1А · Мост\n$checkpointDetails",
            meet to "№99?",
            linkedMeet to "№2\nАнна\nБорис",
            checkpointFinish to "Ф · Мост\n$checkpointDetails",
            conditionFinish to "До 20:00",
        )
        for ((record, expectedDisplayText) in cases) {
            val restored = FirestoreHitchLogRecord(record, TimeZone.UTC).toHitchLogRecord(TimeZone.UTC)
            assertEquals(record, restored)
            assertEquals(expectedDisplayText, restored.displayText)
            val history = HitchLogRecordHistoryEntry(
                historyId = "history",
                editedAt = Instant.parse("2026-12-15T13:01:00Z"),
                changeType = ChangeType.UPDATE,
                time = record.time,
                type = record.type,
                text = record.text,
                checkpointId = record.checkpointId,
                meetParticipantId = record.meetParticipantId,
                meetRawNumber = record.meetRawNumber,
                checkpointCode = record.checkpointCode,
                checkpointDescription = record.checkpointDescription,
                finishCondition = record.finishCondition,
                meetNumber = record.meetNumber,
                meetNames = record.meetNames,
                marks = record.marks,
            )
            assertEquals(
                history,
                FirestoreHitchLogRecordHistoryEntry(history, TimeZone.UTC).toHitchLogRecordHistoryEntry(TimeZone.UTC),
            )
        }
    }

    @Test
    fun markSerializedWithIsoDateAndTimeAndWholeMinutes() {
        val fields = Json.encodeToJsonElement(CheckpointMark.serializer(), mark).jsonObject
        assertEquals("2026-12-15", fields.getValue("date").jsonPrimitive.content)
        assertEquals(LocalTime(12, 30), LocalTime.parse(fields.getValue("time").jsonPrimitive.content))
        assertEquals(90, fields.getValue("restUsed").jsonPrimitive.int)
    }
}
