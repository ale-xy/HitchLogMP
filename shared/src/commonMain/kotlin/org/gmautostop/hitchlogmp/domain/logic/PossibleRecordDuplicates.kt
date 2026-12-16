package org.gmautostop.hitchlogmp.domain.logic

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

private val duplicateInterval = 2.minutes

/**
 * For each record, suggests its closest record of the same type by a different known crew
 * member. The times are interpreted in the chronicle's zone. Ties prefer the earlier record,
 * then the lexicographically smaller id, so the result is stable across snapshot orderings.
 */
fun possibleRecordDuplicates(
    records: List<HitchLogRecord>,
    knownAuthorUids: Set<String>,
    timeZone: TimeZone,
): Map<String, HitchLogRecord> {
    if (knownAuthorUids.size < 2) return emptyMap()
    val closest = mutableMapOf<String, Pair<Duration, HitchLogRecord>>()
    records.asSequence()
        .filter { !it.deleted && it.id.isNotBlank() && it.authorUid?.let(knownAuthorUids::contains) == true }
        .groupBy { it.type }
        .values
        .forEach { group ->
            val ordered = group.map { it to it.time.toInstant(timeZone) }
                .sortedWith(compareBy({ it.second }, { it.first.id }))
            for ((index, pair) in ordered.withIndex()) {
                val (record, time) = pair
                for (next in index + 1 until ordered.size) {
                    val (candidate, candidateTime) = ordered[next]
                    val distance = candidateTime - time
                    if (distance > duplicateInterval) break
                    if (record.authorUid == candidate.authorUid) continue
                    if (closest[record.id]?.first?.let { distance < it } != false) {
                        closest[record.id] = distance to candidate
                    }
                    if (closest[candidate.id]?.first?.let { distance < it } != false) {
                        closest[candidate.id] = distance to record
                    }
                }
            }
        }
    return closest.mapValues { it.value.second }
}
