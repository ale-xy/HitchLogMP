package org.gmautostop.hitchlogmp.domain.model

import kotlinx.datetime.LocalDateTime
import kotlin.time.Instant

data class HitchLogRecord(
    val id: String = "",
    /** Wall-clock time in the chronicle's time zone (see chronicleTimeZone). */
    val time: LocalDateTime,
    val type: HitchLogRecordType = HitchLogRecordType.FREE_TEXT,
    val text: String = "",
    val deleted: Boolean = false,
    val edited: Boolean = false,
    val checkpointId: String? = null,
    val meetParticipantId: String? = null,
    val meetRawNumber: String? = null,
    val marks: List<CheckpointMark> = emptyList(),
    /** Creator of the record. May be absent for records created by earlier clients. */
    val authorUid: String? = null,
    /** Server acknowledgement time for creation. Null during offline writes and for older records. */
    val serverCreatedAt: Instant? = null,
)
