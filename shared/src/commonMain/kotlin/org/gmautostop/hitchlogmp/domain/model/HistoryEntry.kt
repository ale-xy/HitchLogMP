package org.gmautostop.hitchlogmp.domain.model

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime

enum class ChangeType {
    CREATE, UPDATE, DELETE
}

data class HitchLogRecordHistoryEntry(
    val historyId: String,
    val editedAt: Instant,
    val changeType: ChangeType,
    val time: LocalDateTime,
    val type: HitchLogRecordType,
    val text: String,
    val checkpointId: String? = null,
    val meetParticipantId: String? = null,
    val meetRawNumber: String? = null,
    val checkpointCode: String? = null,
    val checkpointDescription: String? = null,
    val finishCondition: String? = null,
    val meetNumber: String? = null,
    val meetNames: String? = null,
    val marks: List<CheckpointMark> = emptyList(),
    val authorUid: String? = null,
)
