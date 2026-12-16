package org.gmautostop.hitchlogmp.console.chronicles

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.gmautostop.hitchlogmp.domain.model.ChangeType
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType

sealed interface ChronicleError {
    data object PermissionDenied : ChronicleError
    data object NotAuthenticated : ChronicleError
    data class Other(val message: String) : ChronicleError
}

sealed interface ChronicleContent {
    data object Loading : ChronicleContent
    data class NoAccess(val raceName: String, val raceNumberLabel: Int?, val publicPage: Boolean = false) : ChronicleContent
    data class Error(val error: ChronicleError) : ChronicleContent
    sealed interface Crew : ChronicleContent {
        val previousCrewId: String?
        val nextCrewId: String?
    }

    data class NoLog(
        val crewName: String,
        val raceNumber: Int?,
        val raceName: String,
        val raceNumberLabel: Int?,
        val raceCaption: String,
        override val previousCrewId: String?,
        override val nextCrewId: String?,
        val publicPage: Boolean = false,
    ) : Crew
    data class Loaded(
        val view: ChronicleView,
        override val previousCrewId: String?,
        override val nextCrewId: String?,
    ) : Crew
}

enum class ChronicleViewMode { CHRONICLE, EDITS }

data class ChronicleView(
    val participantId: String,
    val raceNumber: Int?,
    val crewName: String,
    val raceName: String,
    val raceNumberLabel: Int?,
    val raceCaption: String,
    val records: List<ChronicleRecord>,
    val recordDays: List<ChronicleRecordDay>,
    val edits: List<ChronicleEdit>,
    val editDays: List<ChronicleEditDay>,
    val activeRecordCount: Int,
    val editCount: Int,
    val state: String?,
    val lastSync: String,
    val publicPage: Boolean = false,
)

data class ChronicleRecordDay(val date: LocalDate, val records: List<ChronicleRecord>)
data class ChronicleEditDay(val date: LocalDate, val edits: List<ChronicleEdit>)

data class ChronicleRecord(
    val id: String,
    val time: LocalDateTime,
    val type: HitchLogRecordType,
    val text: String,
    val deleted: Boolean,
    val edits: List<ChronicleEdit>,
    val suffix: String? = null,
)

data class ChronicleEdit(
    val id: String,
    val date: LocalDate,
    val time: String,
    val change: ChangeType,
    val type: HitchLogRecordType,
    val recordTime: String,
    val beforeTime: String?,
    val afterTime: String?,
    val beforeText: String?,
    val afterText: String?,
    val lateByMinutes: Long? = null,
    val selectionChange: ChronicleDiff? = null,
    val markChanges: List<ChronicleDiff> = emptyList(),
)

data class ChronicleDiff(val before: String?, val after: String?)

data class ChronicleState(
    val content: ChronicleContent = ChronicleContent.Loading,
    val viewMode: ChronicleViewMode = ChronicleViewMode.CHRONICLE,
    val showEdits: Boolean = true,
)
