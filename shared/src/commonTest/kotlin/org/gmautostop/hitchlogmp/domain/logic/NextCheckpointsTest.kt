package org.gmautostop.hitchlogmp.domain.logic

import kotlinx.datetime.LocalDateTime
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.model.race.FinishMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NextCheckpointsTest {
    private val one = Checkpoint(id = "one", code = "1")
    private val twoA = Checkpoint(id = "two-a", code = "2А")
    private val twoB = Checkpoint(id = "two-b", code = "2Б")
    private val floating = Checkpoint(id = "floating", code = "А")
    private val finish = Checkpoint(id = "finish", code = FINISH_CODE)
    private val legend = listOf(twoB, finish, floating, twoA, one)

    private fun visit(checkpoint: Checkpoint) = HitchLogRecord(
        time = LocalDateTime(2026, 12, 15, 9, 0),
        type = HitchLogRecordType.CHECKPOINT,
        checkpointId = checkpoint.id,
    )

    @Test
    fun suggestsFirstUnfinishedGroupAndFloatingPoints() {
        assertEquals(listOf(one, floating), suggestNextCheckpoints(legend, emptyList()))
        assertEquals(listOf(twoA, twoB, floating), suggestNextCheckpoints(legend, listOf(visit(one))))
        assertEquals(
            listOf(twoA),
            suggestNextCheckpoints(legend, listOf(visit(twoB), visit(floating), visit(one))),
        )
    }

    @Test
    fun removedOrTextOnlyRecordsDoNotMarkCheckpointAsVisited() {
        val removed = visit(one).copy(deleted = true)
        val oldRecord = visit(one).copy(checkpointId = null, text = "КП 1")
        assertEquals(listOf(one, floating), suggestNextCheckpoints(legend, listOf(removed, oldRecord)))
    }

    @Test
    fun finishIsSuggestedOnlyAfterAllPointsAndNothingIsSuggestedAfterFinish() {
        val visited = listOf(visit(one), visit(twoA), visit(twoB))
        assertEquals(listOf(floating), suggestNextCheckpoints(legend, visited))
        val allVisited = visited + visit(floating)
        val finished = visit(finish).copy(type = HitchLogRecordType.FINISH)
        assertEquals(listOf(finish), suggestNextCheckpoints(legend, allVisited))
        assertEquals(listOf(finish), suggestNextCheckpoints(legend, allVisited + finished.copy(deleted = true)))
        assertEquals(emptyList(), suggestNextCheckpoints(legend, allVisited + finished))
    }

    @Test
    fun absentFinishIsDifferentFromDefaultCheckpointFinish() {
        assertNull(effectiveFinishMode(listOf(one)))
        assertEquals(FinishMode.CHECKPOINT, effectiveFinishMode(legend))
        assertEquals(FinishMode.CONDITION, effectiveFinishMode(listOf(finish.copy(finishMode = FinishMode.CONDITION))))
    }
}
