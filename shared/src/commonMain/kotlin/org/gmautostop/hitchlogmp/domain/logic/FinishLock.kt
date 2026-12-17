package org.gmautostop.hitchlogmp.domain.logic

import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.race.FinishMode

enum class FinishLockDecision { ALLOW, LOCKED, PUBLISHED, NEEDS_FINISH_MODE }

/**
 * Checks a mutation in a race chronicle against the device's current record snapshot.
 * If a legacy chronicle contains several active finishes, each can be corrected independently.
 */
fun checkFinishLock(
    records: List<HitchLogRecord>,
    proposed: HitchLogRecord,
    deleting: Boolean,
    finishMode: FinishMode? = null,
    chroniclesPublished: Boolean = false,
): FinishLockDecision {
    if (chroniclesPublished) return FinishLockDecision.PUBLISHED
    val activeFinishes = records.filter { !it.deleted && it.type == HitchLogRecordType.FINISH }
    if (activeFinishes.isEmpty()) return FinishLockDecision.ALLOW

    if (deleting || proposed.id.isBlank()) return FinishLockDecision.LOCKED
    val finish = activeFinishes.firstOrNull { it.id == proposed.id } ?: return FinishLockDecision.LOCKED
    if (finish.copy(time = proposed.time, text = proposed.text, marks = proposed.marks) != proposed) return FinishLockDecision.LOCKED
    if (finish.marks == proposed.marks) return FinishLockDecision.ALLOW

    val storedMode = when {
        finish.finishCondition != null -> FinishMode.CONDITION
        finish.checkpointCode != null -> FinishMode.CHECKPOINT
        else -> finishMode
    }
    return when (storedMode) {
        FinishMode.CHECKPOINT -> FinishLockDecision.ALLOW
        FinishMode.CONDITION -> FinishLockDecision.LOCKED
        null -> FinishLockDecision.NEEDS_FINISH_MODE
    }
}
