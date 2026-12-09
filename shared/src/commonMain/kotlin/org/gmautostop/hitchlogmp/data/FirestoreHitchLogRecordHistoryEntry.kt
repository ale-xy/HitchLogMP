package org.gmautostop.hitchlogmp.data

import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.datetime.TimeZone
import kotlinx.serialization.Serializable
import org.gmautostop.hitchlogmp.domain.model.ChangeType
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordHistoryEntry
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.toInstant
import org.gmautostop.hitchlogmp.toLocalDateTime
import org.gmautostop.hitchlogmp.toTimestamp

@Serializable
internal data class FirestoreHitchLogRecordHistoryEntry(
    val historyId: String = "",
    val editedAt: Timestamp = Timestamp.now(),
    val changeType: String = "",
    val timestamp: Timestamp = Timestamp.now(),
    val type: HitchLogRecordType = HitchLogRecordType.FREE_TEXT,
    val text: String = ""
) {
    /** [from]'s time is wall-clock time in the chronicle's [timeZone]. */
    constructor(
        from: HitchLogRecordHistoryEntry,
        timeZone: TimeZone,
    ) : this(
        historyId = from.historyId,
        editedAt = from.editedAt.toTimestamp(),
        changeType = from.changeType.name,
        timestamp = from.time.toTimestamp(timeZone),
        type = from.type,
        text = from.text
    )

    /** Shows the stored record moment as wall-clock time in the chronicle's [timeZone]. */
    fun toHitchLogRecordHistoryEntry(timeZone: TimeZone) = HitchLogRecordHistoryEntry(
        historyId = historyId,
        editedAt = editedAt.toInstant(),
        changeType = ChangeType.valueOf(changeType),
        time = timestamp.toLocalDateTime(timeZone),
        type = type,
        text = text
    )
}
