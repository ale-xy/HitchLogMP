package org.gmautostop.hitchlogmp.console.chronicles

import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.domain.model.CheckpointMark
import org.gmautostop.hitchlogmp.domain.model.RecordFields
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE

internal fun HitchLogRecord.toChronicleRecord(
    checkpoints: Map<String, Checkpoint>,
    numbers: Map<String, Int?>,
    edits: List<ChronicleEdit> = emptyList(),
): ChronicleRecord {
    val checkpoint = checkpoints[checkpointId]
    val code = checkpointCode.nonBlank() ?: checkpoint?.code.nonBlank()
    val suffix = when (type) {
        HitchLogRecordType.CHECKPOINT -> code
        HitchLogRecordType.FINISH -> code?.takeUnless { it == FINISH_CODE }?.let { "${Strings.recordCheckpoint} $it" }
        HitchLogRecordType.MEET -> (meetNumber.nonBlank() ?: meetRawNumber.nonBlank()
            ?: numbers[meetParticipantId]?.toString())?.let { "№$it" }
        else -> null
    }
    val details = buildList {
        if (type == HitchLogRecordType.CHECKPOINT || type == HitchLogRecordType.FINISH) {
            (checkpointDescription.nonBlank() ?: checkpoint?.description.nonBlank())?.let { add(it) }
        }
        if (type == HitchLogRecordType.FINISH) finishCondition.nonBlank()?.let { add(it) }
        val lines = marks.mapNotNull { it.line(numbers) }
        if (lines.isNotEmpty()) add("${Strings.publicMarks}:\n${lines.joinToString("\n")}")
        text.nonBlank()?.let { add(it) }
    }
    return ChronicleRecord(id, time, type, details.joinToString("\n"), deleted, edits, suffix)
}

private fun String?.nonBlank() = this?.takeIf(String::isNotBlank)
private fun Int.twoDigits() = toString().padStart(2, '0')


private fun CheckpointMark.line(numbers: Map<String, Int?>): String? {
    val number = crewNumber.nonBlank() ?: rawNumber.nonBlank() ?: numbers[participantId]?.toString()
    val rest = restUsed?.let { "${(it / 60).twoDigits()}:${(it % 60).twoDigits()}" }.orEmpty() +
        restParts?.let { "/$it" }.orEmpty()
    return listOfNotNull(
        number?.let { "№$it" } ?: participantId?.let { "№?" },
        date?.let { "${it.dayOfMonth.twoDigits()}.${it.monthNumber.twoDigits()}.${it.year}" },
        time?.toString()?.take(5),
        rest.nonBlank()?.let { "${Strings.legendRestValue} $it" },
    ).joinToString(" ").nonBlank()
}

internal fun RecordFields.asRecord(id: String) = HitchLogRecord(
    id = id, time = time, type = type, text = text.orEmpty(), checkpointId = checkpointId,
    checkpointCode = checkpointCode, checkpointDescription = checkpointDescription, finishCondition = finishCondition,
    meetParticipantId = meetParticipantId, meetRawNumber = meetRawNumber, meetNumber = meetNumber,
    meetNames = meetNames, marks = marks,
)

internal fun RecordFields.selection(checkpoints: Map<String, Checkpoint>, numbers: Map<String, Int?>): String? {
    val row = asRecord("").copy(text = "", marks = emptyList()).toChronicleRecord(checkpoints, numbers)
    return listOfNotNull(row.suffix, row.text.nonBlank(), meetNames.nonBlank()).joinToString(" · ").nonBlank()
}

internal fun changedMarks(
    old: List<CheckpointMark>,
    new: List<CheckpointMark>,
    numbers: Map<String, Int?>,
): List<ChronicleDiff> = buildList {
    repeat(maxOf(old.size, new.size)) { index ->
        val previous = old.getOrNull(index)
        val current = new.getOrNull(index)
        if (previous != current) {
            fun numbered(mark: CheckpointMark?) = mark?.line(numbers)?.let { "${index + 1}. $it" }
            add(ChronicleDiff(numbered(previous), numbered(current)))
        }
    }
}
