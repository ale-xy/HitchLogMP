package org.gmautostop.hitchlogmp.data

import dev.gitlive.firebase.firestore.BaseTimestamp
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.datetime.TimeZone
import kotlinx.serialization.Serializable
import org.gmautostop.hitchlogmp.domain.model.CheckpointMark
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.toInstant
import org.gmautostop.hitchlogmp.toLocalDateTime
import org.gmautostop.hitchlogmp.toTimestamp

@Serializable
internal data class FirestoreHitchLogRecord(
    val id: String = "",
    val timestamp: Timestamp = Timestamp.now(),
    val type: HitchLogRecordType = HitchLogRecordType.FREE_TEXT,
    val text: String = "",
    val deleted: Boolean = false,
    val edited: Boolean = false,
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
    val serverCreatedAt: BaseTimestamp? = null,
    val lastHistoryId: String? = null,
)  {
    constructor(
        from: HitchLogRecord,
        id: String = from.id,
        timestamp: Timestamp,
    ) : this(
        id = id,
        timestamp = timestamp,
        type = from.type,
        text = from.text,
        deleted = from.deleted,
        edited = from.edited,
        checkpointId = from.checkpointId,
        meetParticipantId = from.meetParticipantId,
        meetRawNumber = from.meetRawNumber,
        checkpointCode = from.checkpointCode,
        checkpointDescription = from.checkpointDescription,
        finishCondition = from.finishCondition,
        meetNumber = from.meetNumber,
        meetNames = from.meetNames,
        marks = from.marks,
        authorUid = from.authorUid,
        serverCreatedAt = from.serverCreatedAt?.toTimestamp(),
    )

    /** [from]'s time is wall-clock time in the chronicle's [timeZone]. */
    constructor(from: HitchLogRecord, timeZone: TimeZone) :
        this(from = from, timestamp = from.time.toTimestamp(timeZone))

    /** Shows the stored moment as wall-clock time in the chronicle's [timeZone]. */
    fun toHitchLogRecord(timeZone: TimeZone) = HitchLogRecord(
        id = id,
        time = timestamp.toLocalDateTime(timeZone),
        type = type,
        text = text,
        deleted = deleted,
        edited = edited,
        checkpointId = checkpointId,
        meetParticipantId = meetParticipantId,
        meetRawNumber = meetRawNumber,
        checkpointCode = checkpointCode,
        checkpointDescription = checkpointDescription,
        finishCondition = finishCondition,
        meetNumber = meetNumber,
        meetNames = meetNames,
        marks = marks,
        authorUid = authorUid,
        serverCreatedAt = (serverCreatedAt as? Timestamp)?.toInstant(),
    )
}
