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
    val checkpointCode: String? = null,
    val checkpointDescription: String? = null,
    val finishCondition: String? = null,
    val meetNumber: String? = null,
    val meetNames: String? = null,
    val marks: List<CheckpointMark> = emptyList(),
    /** Creator of the record. May be absent for records created by earlier clients. */
    val authorUid: String? = null,
    /** Server acknowledgement time for creation. Null during offline writes and for older records. */
    val serverCreatedAt: Instant? = null,
)

val HitchLogRecord.selectionText: String
    get() = formatRecordSelection(checkpointCode, checkpointDescription, finishCondition, meetNumber ?: meetRawNumber, meetNames)

val HitchLogRecord.displayText: String
    get() = listOf(selectionText, marks.displayText(), text).filter(String::isNotBlank).joinToString("\n")

internal fun formatRecordSelection(
    checkpointCode: String?,
    checkpointDescription: String?,
    finishCondition: String?,
    meetNumber: String?,
    meetNames: String?,
): String = listOfNotNull(
    listOfNotNull(checkpointCode, checkpointDescription).filter(String::isNotBlank)
        .joinToString(" · ").takeIf(String::isNotEmpty),
    finishCondition?.takeIf(String::isNotBlank),
    meetNumber?.let { "№$it" },
    meetNames?.takeIf(String::isNotBlank),
).joinToString("\n")

internal fun List<CheckpointMark>.displayText(): String = joinToString("\n") { mark ->
    listOfNotNull(
        (mark.crewNumber ?: mark.rawNumber)?.let { "№$it" } ?: mark.participantId?.let { "№?" },
        mark.date?.toString(),
        mark.time?.toString(),
        mark.restUsed?.let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}" },
        mark.restParts?.toString(),
    ).joinToString(" · ")
}
