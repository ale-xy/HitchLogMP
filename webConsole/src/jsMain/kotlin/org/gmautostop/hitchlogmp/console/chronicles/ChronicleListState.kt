package org.gmautostop.hitchlogmp.console.chronicles

import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.datetime.LocalDateTime
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.dateTimeFormat
import org.gmautostop.hitchlogmp.domain.logic.chronicleTimeZone
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.toLocalDateTime
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.race.RACE_TIME_ZONE

data class ChronicleListItem(
    val participantId: String,
    val raceNumber: Int?,
    val crewNames: String,
    val chronicleType: String,
    val state: String,
    val recordCount: String,
    val editCount: String,
    val hasChronicle: Boolean,
    val lastSync: String,
)

sealed interface ChronicleListError {
    data object NotAuthenticated : ChronicleListError
    data object PermissionDenied : ChronicleListError
    data class Other(val message: String) : ChronicleListError
}

sealed interface ChronicleListState {
    data object Loading : ChronicleListState
    data class Empty(val raceNumber: Int?, val raceName: String, val raceCaption: String, val publicPage: Boolean = false, val timeZone: String = RACE_TIME_ZONE) : ChronicleListState
    data class Loaded(val items: List<ChronicleListItem>, val raceNumber: Int?, val raceName: String, val raceCaption: String, val publicPage: Boolean = false, val timeZone: String = RACE_TIME_ZONE) : ChronicleListState
    data class Error(val error: ChronicleListError) : ChronicleListState
    data class NoAccess(val raceName: String, val raceNumberLabel: Int?, val publicPage: Boolean = false) : ChronicleListState
}

/** Pure summary calculations shared by the list store and its unit tests. */
fun summarizeRecords(records: List<HitchLogRecord>, historyCount: Int = records.count { it.edited }): ChronicleSummary {
    val active = records.filterNot { it.deleted }
    val ending = active.firstOrNull { it.type == HitchLogRecordType.FINISH }
        ?: active.firstOrNull { it.type == HitchLogRecordType.RETIRE }
    val endingLabel = when (ending?.type) {
        HitchLogRecordType.FINISH -> org.gmautostop.hitchlogmp.console.Strings.stateFinish
        HitchLogRecordType.RETIRE -> org.gmautostop.hitchlogmp.console.Strings.stateRetire
        else -> null
    }
    val endingTime = ending?.time?.let(::formatChronicleTime)
    return ChronicleSummary(
        recordCount = active.size,
        editCount = historyCount,
        state = if (endingLabel != null && endingTime != null) "$endingLabel $endingTime" else null,
    )
}

data class ChronicleSummary(val recordCount: Int, val editCount: Int, val state: String?)

internal fun HitchLog?.formatLastSync(): String {
    val log = this ?: return Strings.noValue
    val acceptedAt = log.lastRecordSync?.acceptedAt as? Timestamp ?: return Strings.noValue
    val local = acceptedAt.toLocalDateTime(log.chronicleTimeZone)
    return dateTimeFormat.format(local)
}

fun formatChronicleTime(time: LocalDateTime): String = "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"
