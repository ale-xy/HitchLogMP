package org.gmautostop.hitchlogmp.ui.export

import org.gmautostop.hitchlogmp.domain.model.displayText

import org.gmautostop.hitchlogmp.domain.logic.chronicleTimeZone
import org.gmautostop.hitchlogmp.domain.logic.computeRestDivisions
import org.gmautostop.hitchlogmp.domain.logic.computeRestMinutes
import org.gmautostop.hitchlogmp.domain.logic.formatMinutes
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordHistoryEntry
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.export.ChronicleFormatter
import org.gmautostop.hitchlogmp.formatDateLocale
import org.gmautostop.hitchlogmp.timeFormatForDisplay
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneNames
import org.gmautostop.hitchlogmp.ui.timezone.formatTimeZoneFull
import kotlin.time.Clock

class TextChronicleFormatter(private val timeZoneNames: TimeZoneNames) : ChronicleFormatter {
    
    override suspend fun format(
        log: HitchLog,
        records: List<HitchLogRecord>,
        history: List<Pair<String, HitchLogRecordHistoryEntry>>?,
        exportStrings: ExportStrings
    ): ByteArray {
        val text = buildString {
            append(log.name)
            append("\n")
            append("${exportStrings.timeZoneLabel}: ${formatTimeZoneFull(log.chronicleTimeZone, timeZoneNames, exportStrings.timeZoneNamesLanguage, Clock.System.now())}")
            append("\n\n")

            val recordsByDate = records
                .sortedBy { it.time }
                .groupBy { it.time.date }

            for ((date, dayRecords) in recordsByDate) {
                append(formatDateLocale(date))
                append("\n\n")

                for (record in dayRecords) {
                    val timeStr = timeFormatForDisplay.format(record.time)
                    val typeLabel = exportStrings.recordTypeLabels[record.type]!!
                    append(timeStr)
                    append(" ")
                    append(typeLabel)
                    if (record.displayText.isNotBlank()) {
                        append(" — ")
                        append(record.displayText)
                    }
                    append("\n")
                }
                append("\n")
            }

            append("——————\n")
            val lifts = records.count { it.type == HitchLogRecordType.LIFT }
            val checkpoints = records.count { it.type == HitchLogRecordType.CHECKPOINT }
            val restMin = computeRestMinutes(records)
            val restDivisions = computeRestDivisions(records)

            append("${exportStrings.liftsLabel}: $lifts\n")
            append("${exportStrings.checkpointsLabel}: $checkpoints\n")
            append("${exportStrings.restUsedFull}: ${formatMinutes(restMin)}/$restDivisions\n")
        }
        
        return text.encodeToByteArray()
    }
}
