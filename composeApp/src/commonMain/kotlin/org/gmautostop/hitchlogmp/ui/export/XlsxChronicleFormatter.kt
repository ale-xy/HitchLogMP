package org.gmautostop.hitchlogmp.ui.export

import org.gmautostop.hitchlogmp.domain.model.displayText

import org.gmautostop.hitchlogmp.dateFormat
import org.gmautostop.hitchlogmp.domain.logic.chronicleTimeZone
import org.gmautostop.hitchlogmp.domain.logic.computeRestDivisions
import org.gmautostop.hitchlogmp.domain.logic.computeRestMinutes
import org.gmautostop.hitchlogmp.domain.logic.formatMinutes
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordHistoryEntry
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.export.ChronicleFormatter
import org.gmautostop.hitchlogmp.timeFormatForDisplay
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneNames
import org.gmautostop.hitchlogmp.ui.timezone.formatTimeZoneFull
import kotlin.time.Clock
import org.gmautostop.hitchlogmp.ui.export.xlsx.XlsxArchiver
import org.gmautostop.hitchlogmp.ui.export.xlsx.XlsxBuilder

class XlsxChronicleFormatter(private val timeZoneNames: TimeZoneNames) : ChronicleFormatter {
    
    override suspend fun format(
        log: HitchLog,
        records: List<HitchLogRecord>,
        history: List<Pair<String, HitchLogRecordHistoryEntry>>?,
        exportStrings: ExportStrings
    ): ByteArray {
        val sortedRecords = records
            .sortedBy { it.time }
        
        val workbook = XlsxBuilder.workbook {
            // Chronicle sheet
            sheet(exportStrings.chronicle) {
                headerRow(
                    exportStrings.dateLabel,
                    exportStrings.timeLabel,
                    exportStrings.typeLabel,
                    exportStrings.noteLabel
                )
                
                sortedRecords.forEach { record ->
                    dataRow(
                        dateFormat.format(record.time.date),
                        timeFormatForDisplay.format(record.time),
                        exportStrings.recordTypeLabels[record.type]!!,
                        record.displayText
                    )
                }
            }
            
            // Summary sheet
            sheet(exportStrings.summary) {
                val lifts = records.count { it.type == HitchLogRecordType.LIFT }
                val checkpoints = records.count { it.type == HitchLogRecordType.CHECKPOINT }
                val restMin = computeRestMinutes(records)
                val restDivisions = computeRestDivisions(records)
                
                dataRow(exportStrings.recordsLabel, records.size)
                dataRow(exportStrings.liftsLabel, lifts)
                dataRow(exportStrings.checkpointsLabel, checkpoints)
                dataRow(exportStrings.restUsedFull, "${formatMinutes(restMin)}/$restDivisions")
                dataRow(exportStrings.timeZoneLabel, formatTimeZoneFull(log.chronicleTimeZone, timeZoneNames, exportStrings.timeZoneNamesLanguage, Clock.System.now()))
            }

            // Add history sheets if available
            if (!history.isNullOrEmpty()) {
                XlsxHistoryFormatter.addHistorySheets(this, history, log.chronicleTimeZone, exportStrings)
            }
        }
        
        return XlsxArchiver.createXlsxBytes(workbook)
    }
}
