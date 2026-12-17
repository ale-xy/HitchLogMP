package org.gmautostop.hitchlogmp.domain.logic

import kotlinx.datetime.LocalDateTime
import org.gmautostop.hitchlogmp.domain.model.CheckpointMark
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.race.FinishMode
import kotlin.test.Test
import kotlin.test.assertEquals

class FinishLockTest {
    private val lift = HitchLogRecord(
        id = "lift",
        type = HitchLogRecordType.LIFT,
        time = LocalDateTime(2026, 12, 15, 8, 0),
    )
    private val later = LocalDateTime(2026, 12, 15, 18, 5)
    private val finish = HitchLogRecord(
        id = "finish",
        type = HitchLogRecordType.FINISH,
        time = LocalDateTime(2026, 12, 15, 18, 0),
        checkpointId = "checkpoint",
    )

    @Test
    fun publicationTakesPrecedenceForEveryChronicle() {
        val retire = lift.copy(type = HitchLogRecordType.RETIRE)
        for (record in listOf(finish, retire, lift)) {
            assertEquals(
                FinishLockDecision.PUBLISHED,
                checkFinishLock(listOf(record), record.copy(text = "new"), false, chroniclesPublished = true),
            )
        }
        assertEquals(
            FinishLockDecision.PUBLISHED,
            checkFinishLock(emptyList(), lift.copy(id = ""), false, chroniclesPublished = true),
        )
        assertEquals(FinishLockDecision.ALLOW, checkFinishLock(listOf(retire), retire, deleting = true))
    }

    @Test
    fun deletedFinishDoesNotLockLog() {
        val records = listOf(lift, finish.copy(deleted = true))
        assertEquals(FinishLockDecision.ALLOW, checkFinishLock(records, lift, deleting = true))
        assertEquals(FinishLockDecision.ALLOW, checkFinishLock(records, finish.copy(id = ""), deleting = false))
    }

    @Test
    fun activeFinishLocksOtherRecordsAndCannotBeDeletedOrReplaced() {
        val records = listOf(lift, finish)
        assertEquals(FinishLockDecision.LOCKED, checkFinishLock(records, lift, deleting = false))
        assertEquals(FinishLockDecision.LOCKED, checkFinishLock(records, lift, deleting = true))
        assertEquals(FinishLockDecision.LOCKED, checkFinishLock(records, finish.copy(id = ""), deleting = false))
        assertEquals(FinishLockDecision.LOCKED, checkFinishLock(records, finish, deleting = true))
        assertEquals(
            FinishLockDecision.LOCKED,
            checkFinishLock(records, finish.copy(type = lift.type), deleting = false, FinishMode.CHECKPOINT),
        )
        assertEquals(
            FinishLockDecision.LOCKED,
            checkFinishLock(records, lift.copy(text = "new details"), deleting = false, FinishMode.CHECKPOINT),
        )
        assertEquals(
            FinishLockDecision.LOCKED,
            checkFinishLock(records, finish.copy(checkpointId = "different"), deleting = false, FinishMode.CHECKPOINT),
        )
    }

    @Test
    fun finishCommentCanChangeInBothModes() {
        val proposal = finish.copy(text = "new details")
        for (mode in FinishMode.entries) {
            assertEquals(FinishLockDecision.ALLOW, checkFinishLock(listOf(finish), proposal, false, mode))
        }
    }

    @Test
    fun finishTimeCanChangeAndMarkChangesRequireCheckpointFinish() {
        val records = listOf(finish)
        val timeChange = finish.copy(time = later)
        val markChange = timeChange.copy(marks = listOf(CheckpointMark(rawNumber = "8")))
        assertEquals(FinishLockDecision.ALLOW, checkFinishLock(records, timeChange, deleting = false))
        assertEquals(
            FinishLockDecision.NEEDS_FINISH_MODE,
            checkFinishLock(records, markChange, deleting = false),
        )
        assertEquals(
            FinishLockDecision.ALLOW,
            checkFinishLock(records, markChange, deleting = false, FinishMode.CHECKPOINT),
        )
        assertEquals(
            FinishLockDecision.LOCKED,
            checkFinishLock(records, markChange, deleting = false, FinishMode.CONDITION),
        )
    }

    @Test
    fun bothExistingFinishesCanBeCorrectedInLegacyLog() {
        val duplicate = finish.copy(id = "duplicate", time = later)
        val records = listOf(finish, duplicate)
        assertEquals(FinishLockDecision.ALLOW, checkFinishLock(records, finish.copy(time = later), deleting = false))
        assertEquals(
            FinishLockDecision.ALLOW,
            checkFinishLock(records, duplicate.copy(time = finish.time), deleting = false),
        )
        assertEquals(FinishLockDecision.LOCKED, checkFinishLock(records, duplicate, deleting = true))
    }
}
