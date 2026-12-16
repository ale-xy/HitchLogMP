package org.gmautostop.hitchlogmp.console.chronicles

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.gmautostop.hitchlogmp.dateFormat
import org.gmautostop.hitchlogmp.domain.logic.effectiveStatus
import org.gmautostop.hitchlogmp.domain.logic.sortParticipants
import org.gmautostop.hitchlogmp.domain.model.race.RACE_TIME_ZONE
import kotlin.time.Clock

class ChronicleListStore(
    private val raceId: String,
    private val uid: String,
    private val raceRepository: RaceRepository,
    private val repository: Repository,
    scope: CoroutineScope,
    private val navigate: (ConsoleRoute) -> Unit,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ChronicleListState> = raceRepository.observeRace(raceId).flatMapLatest { raceResponse ->
        when (raceResponse) {
            is Response.Loading -> flowOf(ChronicleListState.Loading)
            is Response.Failure -> flowOf(ChronicleListState.Error(raceResponse.error.toChronicleListError()))
            is Response.Success -> if (!raceResponse.data.isArbiter(uid)) flowOf(ChronicleListState.NoAccess(raceResponse.data.name, raceResponse.data.displayNumber, raceResponse.data.publicPage))
                else combine(raceRepository.observeRaceLogs(raceId), raceRepository.observeParticipants(raceId)) { logs, participants -> logs to participants }
                    .flatMapLatest { (logsResponse, participantsResponse) ->
                        when {
                            logsResponse is Response.Loading || participantsResponse is Response.Loading -> flowOf(ChronicleListState.Loading)
                            logsResponse is Response.Failure -> flowOf(ChronicleListState.Error(logsResponse.error.toChronicleListError()))
                            participantsResponse is Response.Failure -> flowOf(ChronicleListState.Error(participantsResponse.error.toChronicleListError()))
                            else -> observeRows((logsResponse as Response.Success).data, (participantsResponse as Response.Success).data, raceResponse.data)
                        }
                    }
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), ChronicleListState.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeRows(logs: List<HitchLog>, participants: List<Participant>, race: Race): Flow<ChronicleListState> {
        val logsByParticipant = logs.filter { it.participantId != null }.groupBy { it.participantId }
        val rows = sortParticipants(participants).map { participant ->
            val log = logsByParticipant[participant.id]?.minWithOrNull(compareBy<HitchLog> { it.creationTime.seconds }.thenBy { it.id })
            val names = participant.members.map { it.name.trim() }.filter { it.isNotEmpty() }.joinToString("\n").ifEmpty { "—" }
            val base = ChronicleListItem(
                participantId = participant.id, raceNumber = participant.raceNumber, crewNames = names,
                chronicleType = when {
                    log == null -> Strings.noChronicleInList
                    participant.chronicleMode == org.gmautostop.hitchlogmp.domain.model.race.ChronicleMode.PAPER -> Strings.chronicleTypePaper
                    else -> Strings.chronicleTypeApp
                },
                state = if (log == null) "—" else Strings.chronicleInfoRunning,
                recordCount = if (log == null) "—" else "…", editCount = if (log == null) "—" else "…",
                hasChronicle = log != null,
                lastSync = log.formatLastSync(),
            )
            if (log == null) flowOf(base) else combine(
                repository.getLogRecords(log.id), repository.getLogHistory(log.id),
            ) { recordsResponse, historyResponse ->
                val records = (recordsResponse as? Response.Success)?.data
                val history = (historyResponse as? Response.Success)?.data
                val summary = if (records != null && history != null) summarizeRecords(records, history.count { (_, entry) -> entry.changeType != org.gmautostop.hitchlogmp.domain.model.ChangeType.CREATE }) else null
                val loadFailed = recordsResponse is Response.Failure || historyResponse is Response.Failure
                base.copy(
                    state = when {
                        loadFailed -> Strings.chronicleLoadError
                        summary != null -> summary.state ?: Strings.noValue
                        else -> Strings.recordStateUnknown
                    },
                    recordCount = summary?.recordCount?.toString() ?: records?.count { !it.deleted }?.toString() ?: "—",
                    editCount = summary?.editCount?.toString() ?: "—",
                )
            }
        }
        val date = race.startAt?.toLocalDateTime(runCatching { TimeZone.of(race.timeZone) }.getOrDefault(TimeZone.of(RACE_TIME_ZONE)))?.date?.let(dateFormat::format)
        val caption = listOfNotNull(date, Strings.phase(effectiveStatus(race, Clock.System.now()))).joinToString(" · ")
        if (rows.isEmpty()) return flowOf(ChronicleListState.Empty(race.displayNumber, race.name, caption, race.publicPage))
        return combine(rows) { updated -> ChronicleListState.Loaded(updated.toList(), race.displayNumber, race.name, caption, race.publicPage) }
    }

    fun openChronicle(participantId: String) = navigate(ConsoleRoute.Chronicle(raceId, participantId))
}

private fun AppError.toChronicleListError(): ChronicleListError = when (this) {
    AppError.NotAuthenticated -> ChronicleListError.NotAuthenticated
    is AppError.NetworkError -> if (message.contains("permission", true)) ChronicleListError.PermissionDenied else ChronicleListError.Other(message)
    else -> ChronicleListError.Other(displayMessage)
}
