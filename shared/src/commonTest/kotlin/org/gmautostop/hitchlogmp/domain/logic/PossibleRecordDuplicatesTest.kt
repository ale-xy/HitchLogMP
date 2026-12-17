package org.gmautostop.hitchlogmp.domain.logic

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class PossibleRecordDuplicatesTest {
    @Test
    fun matchesClosestActiveSameTypeRecordFromAnotherKnownAuthor() {
        val first = record("first", 10, "a")
        val near = record("near", 11, "b")
        val later = record("later", 12, "b")
        val unknown = record("unknown", 10, "c")
        val differentType = record("different", 10, "b").copy(type = HitchLogRecordType.GET_OFF)
        val deleted = record("deleted", 10, "b").copy(deleted = true)
        val distant = record("distant", 15, "b")
        val matches = possibleRecordDuplicates(
            listOf(later, distant, unknown, first, near, differentType, deleted),
            setOf("a", "b"),
            TimeZone.UTC,
        )

        assertEquals(mapOf(first.id to near, near.id to first, later.id to first), matches)
        assertFalse(matches.containsKey(distant.id))
    }

    private fun record(id: String, minute: Int, author: String) = HitchLogRecord(
        id = id,
        time = LocalDateTime(2026, 12, 15, 10, minute),
        type = HitchLogRecordType.LIFT,
        authorUid = author,
    )
}
