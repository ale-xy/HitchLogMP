package org.gmautostop.hitchlogmp.console.chronicles

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.toInstant
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.history.buildLogHistoryData
import org.gmautostop.hitchlogmp.domain.logic.chronicleTimeZone
import org.gmautostop.hitchlogmp.domain.model.ChangeType
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordHistoryEntry
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.logic.effectiveStatus
import org.gmautostop.hitchlogmp.domain.logic.sortParticipants
import org.gmautostop.hitchlogmp.domain.model.race.RACE_TIME_ZONE
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.dateFormat
import kotlin.time.Clock
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.time.Instant

class ChronicleStore(
    private val raceId: String,
    private val participantId: String,
    private val uid: String,
    private val raceRepository: RaceRepository,
    private val repository: Repository,
    scope: CoroutineScope,
) {
    private val ui = MutableStateFlow(ChronicleState())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val content: Flow<ChronicleContent> = raceRepository.observeRace(raceId).flatMapLatest { raceResponse ->
        when (raceResponse) {
            is Response.Loading -> flowOf(ChronicleContent.Loading)
            is Response.Failure -> flowOf(ChronicleContent.Error(raceResponse.error.chronicleError()))
            is Response.Success -> if (!raceResponse.data.isArbiter(uid)) flowOf(ChronicleContent.NoAccess(raceResponse.data.name, raceResponse.data.displayNumber, raceResponse.data.publicPage))
            else combine(raceRepository.observeRaceLogs(raceId), raceRepository.observeParticipants(raceId)) { logs, participants -> logs to participants }
                .flatMapLatest { (logsResponse, participantsResponse) ->
                    if (logsResponse !is Response.Success || participantsResponse !is Response.Success) {
                        val error = (logsResponse as? Response.Failure)?.error ?: (participantsResponse as? Response.Failure)?.error
                        flowOf(if (error != null) ChronicleContent.Error(error.chronicleError()) else ChronicleContent.Loading)
                    } else {
                        val participants = sortParticipants(participantsResponse.data)
                        val crewIndex = participants.indexOfFirst { it.id == participantId }
                        val participant = participants.getOrNull(crewIndex)
                        fun adjacentCrew(offset: Int): String? =
                            if (crewIndex < 0 || participants.size < 2) null
                            else participants[(crewIndex + offset).mod(participants.size)].id
                        val previousCrewId = adjacentCrew(-1)
                        val nextCrewId = adjacentCrew(1)
                        val crewName = participant?.members?.map { it.name.trim() }?.filter { it.isNotEmpty() }?.joinToString("\n").orEmpty()
                        val log = logsResponse.data.filter { it.participantId == participantId }
                            .minWithOrNull(compareBy<HitchLog> { it.creationTime.seconds }.thenBy { it.id })
                        if (log == null) {
                            flowOf(ChronicleContent.NoLog(
                                crewName = crewName,
                                raceNumber = participant?.raceNumber,
                                raceName = raceResponse.data.name,
                                raceNumberLabel = raceResponse.data.displayNumber,
                                raceCaption = raceCaption(raceResponse.data),
                                previousCrewId = previousCrewId,
                                nextCrewId = nextCrewId,
                                publicPage = raceResponse.data.publicPage,
                            ))
                        } else combine(
                            repository.getLogRecords(log.id),
                            repository.getLogHistory(log.id),
                            raceRepository.observeCheckpoints(raceId).onStart { emit(Response.Loading()) },
                        ) { records, history, legend ->
                            when {
                                records is Response.Loading || history is Response.Loading -> ChronicleContent.Loading
                                records is Response.Failure -> ChronicleContent.Error(records.error.chronicleError())
                                history is Response.Failure -> ChronicleContent.Error(history.error.chronicleError())
                                else -> ChronicleContent.Loaded(
                                    buildView(
                                        log, participant, raceResponse.data,
                                        (records as Response.Success).data, (history as Response.Success).data,
                                        (legend as? Response.Success)?.data.orEmpty().associateBy { it.id },
                                        participants.associate { it.id to it.raceNumber },
                                    ),
                                    previousCrewId = previousCrewId,
                                    nextCrewId = nextCrewId,
                                )
                            }
                        }
                    }
                }
        }
    }

    val state: StateFlow<ChronicleState> = combine(content, ui) { data, controls -> controls.copy(content = data) }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), ChronicleState())

    fun setViewMode(mode: ChronicleViewMode) = ui.update { it.copy(viewMode = mode) }
    fun toggleShowEdits() = ui.update { it.copy(showEdits = !it.showEdits) }

    private fun buildView(log: HitchLog, participant: Participant?, race: Race, records: List<HitchLogRecord>, history: List<Pair<String, HitchLogRecordHistoryEntry>>,
        checkpoints: Map<String, Checkpoint>, numbers: Map<String, Int?>,
    ): ChronicleView {
        val zone = log.chronicleTimeZone
        val built = buildLogHistoryData(history, zone, { it.toString() }, ::time, { dateTime ->
            val local = dateTime
            "${local.dayOfMonth.toString().padStart(2, '0')}.${local.monthNumber.toString().padStart(2, '0')}.${local.year} ${time(local)}"
        })
        val groups = built.byRecordGroups.associateBy { it.recordId }
        val currentRecords = records.map { record ->
            record.toChronicleRecord(checkpoints, numbers, groups[record.id]?.entries.orEmpty().filter { it.changeType != ChangeType.CREATE }.map { it.toEdit(zone, checkpoints, numbers) })
        }
        val removedRecords = built.byRecordGroups.filter { it.isDeleted && records.none { record -> record.id == it.recordId } }.mapNotNull { group ->
            val entry = group.entries.lastOrNull() ?: return@mapNotNull null
            val fields = entry.before ?: return@mapNotNull null
            fields.asRecord(group.recordId).copy(deleted = true).toChronicleRecord(
                checkpoints, numbers,
                group.entries.filter { it.changeType != ChangeType.CREATE }.map { it.toEdit(zone, checkpoints, numbers) },
            )
        }
        val allRecords = (currentRecords + removedRecords).sortedBy { it.time }
        val editCount = history.count { (_, entry) -> entry.changeType != ChangeType.CREATE }
        val summary = summarizeRecords(allRecords.map { HitchLogRecord(it.id, it.time, it.type, it.text, it.deleted, groups[it.id]?.entries?.any { version -> version.changeType != ChangeType.CREATE } == true) }, editCount)
        val edits = built.byTimeGroups.flatMap { it.entries }.map { entry ->
            entry.toEdit(zone, checkpoints, numbers)
        }
        return ChronicleView(participantId, participant?.raceNumber, participant?.members?.joinToString("\n") { it.name } ?: "—",
            race.name, race.displayNumber, raceCaption(race), allRecords, allRecords.groupBy { it.time.date }.map { (date, dayRecords) -> ChronicleRecordDay(date, dayRecords) },
            edits, edits.groupBy { it.date }.map { (date, dayEdits) -> ChronicleEditDay(date, dayEdits) }, summary.recordCount, summary.editCount, summary.state,
            lastSync = log.formatLastSync(), publicPage = race.publicPage)
    }

    private fun org.gmautostop.hitchlogmp.domain.model.LogHistoryEntry.toEdit(
        zone: TimeZone,
        checkpoints: Map<String, Checkpoint>,
        numbers: Map<String, Int?>,
    ): ChronicleEdit {
        val at = editedAt.toLocalDateTime(zone)
        return ChronicleEdit(historyId, at.date, time(at), changeType, recordType,
            after?.formattedTime ?: before?.formattedTime ?: "—", before?.formattedTime, after?.formattedTime, before?.text, after?.text,
            selectionChange = ChronicleDiff(before?.selection(checkpoints, numbers), after?.selection(checkpoints, numbers))
                .takeIf { it.before != it.after },
            markChanges = changedMarks(before?.marks.orEmpty(), after?.marks.orEmpty(), numbers),
            lateByMinutes = if (changeType == ChangeType.CREATE) after?.time?.let { recordTime ->
                val secondsLate = (editedAt - recordTime.toInstant(zone)).inWholeSeconds
                when {
                    secondsLate >= 120 -> (secondsLate + 59) / 60
                    secondsLate <= -120 -> (secondsLate - 59) / 60
                    else -> null
                }
            } else null)
    }

    private fun time(value: kotlinx.datetime.LocalDateTime) = "${value.hour.toString().padStart(2, '0')}:${value.minute.toString().padStart(2, '0')}"

}

internal fun raceCaption(race: Race): String {
    val zone = runCatching { TimeZone.of(race.timeZone) }.getOrDefault(TimeZone.of(RACE_TIME_ZONE))
    val date = race.startAt?.toLocalDateTime(zone)?.date?.let(dateFormat::format)
    return listOfNotNull(date, Strings.phase(effectiveStatus(race, Clock.System.now()))).joinToString(" · ")
}

private fun AppError.chronicleError(): ChronicleError = when (this) {
    AppError.NotAuthenticated -> ChronicleError.NotAuthenticated
    is AppError.NetworkError -> if (message.contains("permission", true)) ChronicleError.PermissionDenied else ChronicleError.Other(message)
    else -> ChronicleError.Other(displayMessage)
}
