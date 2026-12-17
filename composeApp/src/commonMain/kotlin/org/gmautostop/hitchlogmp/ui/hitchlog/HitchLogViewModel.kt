package org.gmautostop.hitchlogmp.ui.hitchlog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.logic.FinishLockDecision
import org.gmautostop.hitchlogmp.domain.logic.checkFinishLock
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.logic.chronicleTimeZone
import org.gmautostop.hitchlogmp.domain.logic.computeLiveRestMinutes
import org.gmautostop.hitchlogmp.domain.logic.computeLiveState
import org.gmautostop.hitchlogmp.domain.logic.computeRestDivisions
import org.gmautostop.hitchlogmp.domain.logic.formatMinutes
import org.gmautostop.hitchlogmp.domain.logic.nextActionLadder
import org.gmautostop.hitchlogmp.domain.logic.possibleRecordDuplicates
import org.gmautostop.hitchlogmp.domain.logic.timeZoneOrDevice
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordHistoryEntry
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.export.ChronicleFormatter
import org.gmautostop.hitchlogmp.export.ExportFormat
import org.gmautostop.hitchlogmp.export.FileSaver
import org.gmautostop.hitchlogmp.ui.ViewState
import org.gmautostop.hitchlogmp.ui.export.ExportStrings
import org.gmautostop.hitchlogmp.ui.export.buildExportStrings
import org.gmautostop.hitchlogmp.ui.races.ChronicleAuthor
import org.gmautostop.hitchlogmp.ui.races.chronicleAuthors
import org.gmautostop.hitchlogmp.ui.races.crewLabel
import org.gmautostop.hitchlogmp.ui.races.displayTitle
import org.lighthousegames.logging.logging

private data class RaceChronicleInfo(
    val race: Race?,
    val crew: String?,
    val recordAuthors: Map<String, ChronicleAuthor>,
    val possibleDuplicates: Map<String, HitchLogRecord>,
    val totalCheckpoints: Int?,
    val finishCheckpoint: Checkpoint?,
    val checkpointsById: Map<String, Checkpoint>,
    val markCrewNumbers: Map<String, String>,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HitchLogViewModel(
    private val logId: String,
    private val repository: Repository,
    private val raceRepository: RaceRepository,
    private val formatters: Map<ExportFormat, ChronicleFormatter>,
    private val fileSaver: FileSaver
) : ViewModel() {
    
    val state: StateFlow<ViewState<HitchLogState>>
        field = MutableStateFlow<ViewState<HitchLogState>>(ViewState.Loading)

    private val _currentTime = MutableStateFlow(Clock.System.now())

    private var exportStrings: ExportStrings? = null

    private suspend fun getExportStrings(): ExportStrings {
        return exportStrings ?: run {
            val strings = buildExportStrings()
            exportStrings = strings
            strings
        }
    }

    sealed interface ExportEvent {
        data object Preparing : ExportEvent
        data class Error(val message: String) : ExportEvent
    }

    private val _exportEvents = MutableSharedFlow<ExportEvent>()
    val exportEvents: SharedFlow<ExportEvent> = _exportEvents.asSharedFlow()

    init {
        // Start minute-aligned timer
        viewModelScope.launch {
            // Minute boundaries are the same in every zone with a whole-minute offset
            val nowLocal = Clock.System.now().toLocalDateTime(TimeZone.UTC)
            val secondsIntoMinute = nowLocal.second
            val initialDelay = (60 - secondsIntoMinute) * 1000L
            
            delay(initialDelay)
            _currentTime.value = Clock.System.now()
            
            while (true) {
                delay(60_000)
                _currentTime.value = Clock.System.now()
            }
        }
        
        viewModelScope.launch {
            repository.getLog(logId)
                .distinctUntilChanged()
                .flatMapLatest { logResponse ->
                    when (logResponse) {
                        is Response.Loading -> flowOf(ViewState.Loading)
                        is Response.Failure -> flowOf(ViewState.Error(logResponse.error))
                        is Response.Success -> repository.getLogRecords(logId)
                            .flatMapLatest { recordResponse ->
                                when (recordResponse) {
                                    is Response.Loading -> flowOf(ViewState.Loading)
                                    is Response.Failure -> flowOf(ViewState.Error(recordResponse.error))
                                    is Response.Success -> {
                                        val log = logResponse.data
                                        val raceInfo = if (log.isRaceLog) {
                                            val haveLinkedMarks = recordResponse.data.any { record ->
                                                record.type in setOf(HitchLogRecordType.FINISH, HitchLogRecordType.CHECKPOINT) &&
                                                    record.marks.any { it.participantId != null }
                                            }
                                            val markCrewNumbers = if (haveLinkedMarks) {
                                                raceRepository.observePublicParticipants(log.raceId).map { response ->
                                                    (response as? Response.Success)?.data.orEmpty().mapNotNull { crew ->
                                                        crew.raceNumber?.let { crew.id to it.toString() }
                                                    }.toMap()
                                                }
                                            } else flowOf(emptyMap())
                                            combine(
                                                raceRepository.observeRace(log.raceId),
                                                raceRepository.observeMyParticipant(log.raceId),
                                                raceRepository.observeCheckpoints(log.raceId),
                                                markCrewNumbers,
                                            ) { race, participant, checkpoints, crewNumbers ->
                                                val crew = (participant as? Response.Success)?.data
                                                    ?.takeIf { it.id == log.participantId }
                                                val points = (checkpoints as? Response.Success)?.data
                                                val authors = crew.chronicleAuthors()
                                                RaceChronicleInfo(
                                                    race = (race as? Response.Success)?.data,
                                                    crew = crew?.crewLabel(),
                                                    recordAuthors = authors,
                                                    possibleDuplicates = possibleRecordDuplicates(
                                                        recordResponse.data,
                                                        authors.keys,
                                                        log.chronicleTimeZone,
                                                    ),
                                                    totalCheckpoints = points?.count { it.code != FINISH_CODE },
                                                    finishCheckpoint = points?.firstOrNull { it.code == FINISH_CODE },
                                                    checkpointsById = points.orEmpty().associateBy(Checkpoint::id),
                                                    markCrewNumbers = crewNumbers,
                                                )
                                            }
                                        } else flowOf(null)
                                        combine(flowOf(recordResponse.data), _currentTime, raceInfo) { records, currentTime, info ->
                                            // Records are in the chronicle's zone, so "now" must be too
                                            val currentTimeLocal = currentTime.toLocalDateTime(
                                                logResponse.data.chronicleTimeZone
                                            )
                                            val liveState = computeLiveState(records)
                                            
                                            // Calculate rest time (live if on rest, static otherwise)
                                            val restUsedMin = computeLiveRestMinutes(records, currentTimeLocal)
                                            val restUsedDivisions = computeRestDivisions(records)
                                            val legend = info?.race?.legend
                                            val restLeftMinutes = legend?.restMinutes?.let {
                                                formatMinutes((it - restUsedMin).coerceAtLeast(0))
                                            }
                                            val restLeftParts = legend?.restParts?.let {
                                                (it - restUsedDivisions).coerceAtLeast(0)
                                            }
                                            val restLeftDisplay = when {
                                                restLeftParts == null -> restLeftMinutes
                                                else -> "${restLeftMinutes ?: "—"}/$restLeftParts"
                                            }
                                            
                                            // Preserve current toggle state across record updates
                                            val currentShowUsed = (state.value as? ViewState.Show<HitchLogState>)
                                                ?.value?.summary?.showUsed ?: true
                                            
                                            ViewState.Show(
                                                HitchLogState(
                                                    logId = logId,
                                                    ownerUid = log.userId,
                                                    logName = logResponse.data.name,
                                                    teamId = logResponse.data.teamId,
                                                    team = logResponse.data.team,
                                                    comment = logResponse.data.comment,
                                                    color = logResponse.data.color,
                                                    timeZone = logResponse.data.timeZone,
                                                    records = records,
                                                    summary = SummaryCardState(
                                                        lifts = records.count { it.type == HitchLogRecordType.LIFT },
                                                        checkpoints = if (log.isRaceLog) {
                                                            records.count { it.type == HitchLogRecordType.CHECKPOINT }
                                                        } else null,
                                                        totalCheckpoints = info?.totalCheckpoints,
                                                        restUsedDisplay = "${formatMinutes(restUsedMin)}/$restUsedDivisions",
                                                        restLeftDisplay = restLeftDisplay,
                                                        showUsed = currentShowUsed,
                                                        liveState = liveState
                                                    ),
                                                    ladder = nextActionLadder(records),
                                                    raceId = logResponse.data.raceId,
                                                    raceTitle = info?.race?.displayTitle(),
                                                    raceCrew = info?.crew,
                                                    recordAuthors = info?.recordAuthors.orEmpty(),
                                                    possibleDuplicates = info?.possibleDuplicates.orEmpty(),
                                                    finishCheckpoint = info?.finishCheckpoint,
                                                    chroniclesPublished = info?.race?.chroniclesPublishedAt != null,
                                                    checkpointsById = info?.checkpointsById.orEmpty(),
                                                    markCrewNumbers = info?.markCrewNumbers.orEmpty(),
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                    }
                }
                .collect { state.value = it }
        }
    }

    suspend fun deletePossibleDuplicate(record: HitchLogRecord, otherId: String): AppError? {
        val current = (state.value as? ViewState.Show)?.value ?: return AppError.NotFound
        if (current.raceId.isBlank()) return AppError.NotFound
        val records = when (val response = repository.getLogRecords(logId).first { it !is Response.Loading }) {
            is Response.Success -> response.data
            is Response.Failure -> return response.error
            is Response.Loading -> return AppError.NotFound
        }
        val matches = possibleRecordDuplicates(
            records,
            current.recordAuthors.keys,
            timeZoneOrDevice(current.timeZone),
        )
        if (matches[record.id]?.id != otherId && matches[otherId]?.id != record.id) return null
        val latest = records.firstOrNull { it.id == record.id } ?: return null
        if (checkFinishLock(records, latest, deleting = true) != FinishLockDecision.ALLOW) {
            return AppError.RaceChronicleFinished
        }
        return when (val response = repository.deleteRecord(logId, latest).first { it !is Response.Loading }) {
            is Response.Failure -> response.error
            else -> null
        }
    }

    fun toggleRestDisplay() {
        val currentState = state.value
        if (currentState is ViewState.Show) {
            val currentSummary = currentState.value.summary
            val updatedSummary = currentSummary.copy(
                showUsed = !currentSummary.showUsed
            )
            val updatedHitchLogState = currentState.value.copy(
                summary = updatedSummary
            )
            state.value = ViewState.Show(updatedHitchLogState)
        }
    }

    fun export(format: ExportFormat) {
        viewModelScope.launch {
            try {
                _exportEvents.emit(ExportEvent.Preparing)
                val currentState = state.value
                if (currentState !is ViewState.Show) return@launch
                
                val hitchLogState = currentState.value
                val log = HitchLog(
                    id = logId,
                    name = hitchLogState.logName,
                    teamId = hitchLogState.teamId,
                    timeZone = hitchLogState.timeZone
                )
                val records = hitchLogState.records
                val history = getHistoryForExport()
                
                val formatter = formatters[format] ?: error("No formatter for $format")
                val strings = getExportStrings()
                val bytes = withContext(Dispatchers.Default) {
                    formatter.format(log, records, history, strings)
                }
                
                val fileName = "${sanitizeFileName(log.name)}.${format.extension}"
                fileSaver.save(fileName, bytes, format)
                
            } catch (e: Exception) {
                logger.e(err = e) { "Export ${format.extension} failed" }
                val errorMsg = e.message?.takeIf { it.isNotBlank() } 
                    ?: e::class.simpleName 
                    ?: "Unknown error"
                _exportEvents.emit(ExportEvent.Error(errorMsg))
            }
        }
    }
    
    private suspend fun getHistoryForExport(): List<Pair<String, HitchLogRecordHistoryEntry>>? {
        return try {
            repository.getLogHistory(logId)
                .first { it is Response.Success || it is Response.Failure }
                .let { response ->
                    when (response) {
                        is Response.Success -> response.data.takeIf { it.isNotEmpty() }
                        else -> null
                    }
                }
        } catch (e: Exception) {
            null  // Non-blocking - export continues without history
        }
    }

    /**
     * Sanitizes a file name by trimming whitespace and replacing invalid characters.
     */
    private fun sanitizeFileName(name: String): String {
        return name.trim()
            .replace(Regex("[/\\\\:*?\"<>|]"), "_")
            .ifEmpty { "export" }
    }

    companion object {
        val logger = logging()
    }
}
