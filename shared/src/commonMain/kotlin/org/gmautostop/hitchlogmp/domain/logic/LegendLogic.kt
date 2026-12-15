package org.gmautostop.hitchlogmp.domain.logic

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.model.race.FinishMode
import org.gmautostop.hitchlogmp.domain.model.race.Legend
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceKind

/**
 * Checkpoint group info: [group] is the numeric group number (1, 2, ...), [isFloating] is true
 * for floating checkpoints (code like "А", "Б" — any order), [isOrdered] is true for strictly
 * ordered checkpoints (code like "1", "2"), false for "any order in group" (code like "1А", "1Б").
 * Null group means floating (or finish).
 */
data class CheckpointGroup(
    val group: Int?,
    val isFloating: Boolean,
    val isOrdered: Boolean,
)

/**
 * Determines the checkpoint group from its code.
 * - "1", "2", ... → ordered checkpoints, group = number, isOrdered = true
 * - "1А", "1Б", ... → any order in group, group = number, isOrdered = false
 * - "А", "Б", ... → floating, group = null, isFloating = true
 */
fun Checkpoint.groupInfo(): CheckpointGroup {
    val code = this.code
    if (code.isBlank()) return CheckpointGroup(group = null, isFloating = true, isOrdered = false)
    val firstChar = code.first()
    if (firstChar.isDigit()) {
        // Find the numeric prefix: "1А" → "1", "12Б" → "12"
        var i = 0
        while (i < code.length && code[i].isDigit()) i++
        val numStr = code.substring(0, i)
        val group = numStr.toIntOrNull()
        if (i < code.length) {
            // Has suffix like "А", "Б" → any order in group
            return CheckpointGroup(group = group, isFloating = false, isOrdered = false)
        } else {
            // Pure number like "1", "2" → strictly ordered
            return CheckpointGroup(group = group, isFloating = false, isOrdered = true)
        }
    } else {
        // Starts with a letter like "А", "Б" → floating
        return CheckpointGroup(group = null, isFloating = true, isOrdered = false)
    }
}

/**
 * Sort checkpoints for display in the legend:
 * 1. Ordered checkpoints by group, then by code
 * 2. Floating checkpoints by code
 * 3. Finish (code "Ф")
 */
fun sortCheckpointsForLegend(checkpoints: List<Checkpoint>): List<Checkpoint> =
    checkpoints.sortedWith(compareBy(
        { it.code == "Ф" }, // finish is always last, including after floating checkpoints
        { it.groupInfo().isFloating }, // false first (ordered), then true (floating)
        { it.groupInfo().group ?: Int.MAX_VALUE },
        { it.code },
    ))

/** The legend's finish mode, or null when the legend has no finish. */
fun effectiveFinishMode(checkpoints: List<Checkpoint>): FinishMode? =
    checkpoints.firstOrNull { it.code == FINISH_CODE }?.let { it.finishMode ?: FinishMode.CHECKPOINT }

/** Suggests unvisited checkpoints in the first unfinished group and any unvisited floating points. */
fun suggestNextCheckpoints(
    checkpoints: List<Checkpoint>,
    records: List<HitchLogRecord>,
): List<Checkpoint> {
    val activeRecords = records.filterNot { it.deleted }
    if (activeRecords.any { it.type == HitchLogRecordType.FINISH }) return emptyList()

    val visitedIds = activeRecords
        .filter { it.type == HitchLogRecordType.CHECKPOINT }
        .mapNotNull { it.checkpointId }
        .toSet()
    val unvisited = checkpoints.filter { it.code != FINISH_CODE && it.id !in visitedIds }
    if (unvisited.isEmpty()) return checkpoints.filter { it.code == FINISH_CODE }

    val nextGroup = unvisited.mapNotNull { it.groupInfo().group }.minOrNull()
    return sortCheckpointsForLegend(unvisited.filter {
        val group = it.groupInfo()
        group.isFloating || group.group == nextGroup
    })
}

/**
 * Generates the plain text legend from the structured legend and checkpoints.
 * Format matches LegendText.dc.html (desktop) and m-LegendText.dc.html (mobile).
 */
fun generateLegendText(
    race: Race,
    legend: Legend,
    checkpoints: List<Checkpoint>,
): String {
    val sb = StringBuilder()
    val title = race.raceTitle()
    sb.append(title).append("\n\n")

    // Start
    if (legend.startPlace.isNotBlank() || legend.startType.isNotBlank() || race.startAt != null) {
        val startAtStr = race.startAt?.let { formatStartTime(it, race.timeZone) } ?: ""
        val startParts = mutableListOf<String>()
        if (startAtStr.isNotBlank()) startParts.add(startAtStr)
        if (legend.startPlace.isNotBlank()) startParts.add(legend.startPlace)
        if (legend.startType.isNotBlank()) startParts.add(legend.startType.lowercase())
        sb.append("Старт: ").append(startParts.joinToString(", ")).append("\n\n")
    }

    // Checkpoints
    val sortedCps = sortCheckpointsForLegend(checkpoints)
    for (cp in sortedCps) {
        if (cp.code != "Ф") {
            sb.append("КП ${cp.code}: ${cp.description}")
            sb.append("\n")
        }
    }
    sb.append("\n")

    // Finish
    val finishCp = checkpoints.firstOrNull { it.code == "Ф" }
    if (finishCp != null) {
        sb.append("Финиш: ${finishCp.description}")
        sb.append("\n\n")
    } else if (legend.startPlace.isNotBlank() || legend.startCoords.isNotBlank()) {
        // No finish checkpoint, but we might have finish info elsewhere
        // The design shows finish as a separate section
    }

    // Rest, КВП, СБ
    val restParts = mutableListOf<String>()
    if (legend.restMinutes != null && legend.restParts != null) {
        restParts.add("Рест: ${formatLegendMinutes(legend.restMinutes!!)}/${legend.restParts}")
    } else if (legend.restMinutes != null) {
        restParts.add("Рест: ${formatLegendMinutes(legend.restMinutes!!)}")
    } else if (legend.restParts != null) {
        restParts.add("Рест: ${legend.restParts} частей")
    }
    if (legend.controlTimeMinutes != null) {
        restParts.add("КВП: ${formatControlTime(legend.controlTimeMinutes!!)}")
    }
    if (legend.safetyDeadline != null) {
        val sbStr = formatSafetyDeadline(legend.safetyDeadline!!, race.timeZone)
        restParts.add("СБ: $sbStr")
    }
    if (restParts.isNotEmpty()) {
        sb.append(restParts.joinToString("\n")).append("\n\n")
    }

    // Closures
    if (legend.closures.isNotEmpty()) {
        sb.append("Закрытия:\n")
        for (closure in legend.closures) {
            sb.append(closure).append("\n")
        }
        if (legend.closuresNote.isNotBlank()) {
            sb.append(legend.closuresNote).append("\n")
        }
        sb.append("\n")
    }

    val arbiters = race.publicArbiters.mapNotNull { arbiter ->
        listOfNotNull(arbiter.name.takeIf(String::isNotBlank), arbiter.contact?.takeIf(String::isNotBlank))
            .joinToString(" — ").takeIf(String::isNotEmpty)
    }
    if (arbiters.isNotEmpty()) {
        sb.append("Арбитр: ").append(arbiters.joinToString(", ")).append('\n')
    }

    // Free text
    if (legend.freeText.isNotBlank()) {
        sb.append("\n").append(legend.freeText)
    }

    legend.mapUrl?.takeIf { it.isNotBlank() }?.let { sb.append("\n\nКарта: ").append(it) }

    return sb.toString().trim()
}

/** Formats the start time as "HH:mm dd.MM.yyyy" in the race's time zone. */
private fun formatStartTime(instant: Instant, zoneId: String): String {
    val timeZone = TimeZone.of(zoneId)
    val zdt = instant.toLocalDateTime(timeZone)
    return "${zdt.hour.toString().padStart(2, '0')}:${zdt.minute.toString().padStart(2, '0')} ${zdt.dayOfMonth}.${zdt.monthNumber.toString().padStart(2, '0')}.${zdt.year}"
}

/** Formats the safety deadline as "HH:mm dd.MM.yyyy" in the race's time zone. */
private fun formatSafetyDeadline(instant: Instant, zoneId: String): String {
    val timeZone = TimeZone.of(zoneId)
    val zdt = instant.toLocalDateTime(timeZone)
    return "${zdt.hour.toString().padStart(2, '0')}:${zdt.minute.toString().padStart(2, '0')} ${zdt.dayOfMonth}.${zdt.monthNumber.toString().padStart(2, '0')}.${zdt.year}"
}

/** Race title helper: "185 соревнования Гильдии. Парные гонки" or similar. */
fun Race.raceTitle(): String {
    val parts = mutableListOf<String>()
    val kindTitle = when (kind) {
        RaceKind.SOLO -> "Одиночные гонки"
        RaceKind.PAIR -> "Парные гонки"
        RaceKind.TEAM -> "Командные гонки"
    }
    if (name.isNotBlank() && name != kindTitle) parts.add(name)
    parts.add(kindTitle)
    return parts.joinToString(". ")
}

private fun formatControlTime(minutes: Int): String =
    if (minutes % 60 == 0) "${minutes / 60} часов" else formatLegendMinutes(minutes)

private fun formatLegendMinutes(minutes: Int): String =
    "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"
