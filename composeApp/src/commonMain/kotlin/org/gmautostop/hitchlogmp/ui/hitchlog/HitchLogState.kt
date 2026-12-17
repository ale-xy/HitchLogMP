package org.gmautostop.hitchlogmp.ui.hitchlog

import org.gmautostop.hitchlogmp.domain.logic.LiveState
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.LogColor
import org.gmautostop.hitchlogmp.ui.components.UiText
import org.gmautostop.hitchlogmp.ui.races.ChronicleAuthor
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint

data class SummaryCardState(
    val lifts: Int,
    val checkpoints: Int?,
    val restUsedDisplay: String,
    val restLeftDisplay: String?,
    val showUsed: Boolean = true,
    val liveState: LiveState?,
    val totalCheckpoints: Int? = null,
)

data class HitchLogState(
    val logId: String,
    val logName: String,
    val teamId: String,
    val team: String? = null,
    val comment: String? = null,
    val color: LogColor = LogColor.BLUE,
    /** Stored zone id of the chronicle (null — device zone); record times are in this zone. */
    val timeZone: String? = null,
    val records: List<HitchLogRecord>,
    val summary: SummaryCardState,
    val ladder: List<HitchLogRecordType>,
    val raceId: String = "",
    val raceTitle: UiText? = null,
    val raceCrew: String? = null,
    val recordAuthors: Map<String, ChronicleAuthor> = emptyMap(),
    val possibleDuplicates: Map<String, HitchLogRecord> = emptyMap(),
    val finishCheckpoint: Checkpoint? = null,
    val ownerUid: String = "",
    val chroniclesPublished: Boolean = false,
    val checkpointsById: Map<String, Checkpoint> = emptyMap(),
    val markCrewNumbers: Map<String, String> = emptyMap(),
)
