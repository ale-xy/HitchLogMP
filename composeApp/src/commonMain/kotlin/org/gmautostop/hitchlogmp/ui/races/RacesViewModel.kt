package org.gmautostop.hitchlogmp.ui.races

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.MyRace
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.ui.ViewState
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private fun minuteTicks(now: () -> Instant = Clock.System::now) = flow {
    while (true) {
        emit(now())
        delay(1.minutes)
    }
}

internal class MyRacesViewModel(
    races: Flow<Response<List<MyRace>>>,
    now: () -> Instant,
) : ViewModel() {
    constructor(repository: RaceRepository) : this(repository.observeMyRaces(), Clock.System::now)

    val state = combine(races, minuteTicks(now), ::mapMyRaces)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), ViewState.Loading)
}

internal enum class RaceTab { LEGEND, PARTICIPANTS }

internal sealed interface RaceDetailEvent {
    data class ChronicleCreated(val logId: String) : RaceDetailEvent
    data class OperationFailed(val error: AppError) : RaceDetailEvent
}

internal class RaceDetailViewModel(
    raceId: String,
    private val repository: RaceRepository,
    private val chronicles: Repository,
) : ViewModel() {
    private val selectedTab = MutableStateFlow(RaceTab.LEGEND)
    private val linkSheetVisible = MutableStateFlow(false)
    private val selectedChronicleId = MutableStateFlow<String?>(null)
    private val linkingChronicle = MutableStateFlow(false)
    private val _events = Channel<RaceDetailEvent>(Channel.BUFFERED)
    val events: Flow<RaceDetailEvent> = _events.receiveAsFlow()
    private val raceLogs = repository.observeMyRaceLogs()
    private val personalLogs = chronicles.getLogs()
    private val detail = combine(
        repository.observeRace(raceId),
        repository.observeMyParticipant(raceId),
        repository.observeCheckpoints(raceId),
        repository.observePublicParticipants(raceId),
        minuteTicks(),
        ::mapRaceDetail,
    )

    private val linkOptions = combine(linkSheetVisible, selectedChronicleId, linkingChronicle) { sheet, selected, linking ->
        Triple(sheet, selected, linking)
    }
    val state = combine(detail, raceLogs, personalLogs, selectedTab, linkOptions) { result, logs, mine, tab, optionsState ->
        val (sheet, selected, linking) = optionsState
        when (result) {
            is ViewState.Show -> {
                val value = result.value
                val raceLog = (logs as? Response.Success)?.data?.firstOrNull {
                    it.raceId == value.race?.id && it.participantId == value.participant?.id
                }
                val options = (mine as? Response.Success)?.data?.let(::eligibleLogsForRaceLink).orEmpty().map(HitchLog::toLinkableChronicleUi)
                ViewState.Show(value.copy(
                    tab = tab,
                    raceLog = raceLog,
                    hasCheckedRaceLogs = logs is Response.Success,
                    linkSheetVisible = sheet && value.race?.cancellation == null && value.participant != null && logs is Response.Success && (raceLog == null || linking),
                    linkableLogs = options,
                    selectedChronicleId = selected?.takeIf { id -> options.any { it.id == id } },
                    isLinkingChronicle = linking,
                ))
            }
            else -> result
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), ViewState.Loading)

    // Only suppress overlapping writes. A failed sync must be eligible on the next state update.
    private var syncingKey: String? = null
    private var lastSyncAttempt: Pair<String, Instant>? = null

    init {
        viewModelScope.launch {
            state.collect { result ->
                val detail = (result as? ViewState.Show)?.value ?: return@collect
                if (detail.race?.cancellation != null) return@collect
                val log = detail.raceLog ?: return@collect
                val participant = detail.participant ?: return@collect
                if (log.memberUids == participant.memberUids) return@collect
                val syncKey = "${log.id}:${participant.memberUids.joinToString(",")}"
                if (syncingKey == syncKey) return@collect
                val now = Clock.System.now()
                val previous = lastSyncAttempt
                if (previous?.first == syncKey && now - previous.second < 30.seconds) return@collect
                syncingKey = syncKey
                lastSyncAttempt = syncKey to now
                try {
                    var failure: AppError? = null
                    for (attempt in 0..2) {
                        when (val response = repository.syncRaceLogMembers(log.id, log.raceId, participant.id).first { it !is Response.Loading }) {
                            is Response.Failure -> {
                                failure = response.error
                                if (attempt < 2) {
                                    delay((attempt + 1) * 2_000L)
                                    val latest = (state.value as? ViewState.Show)?.value
                                    val latestKey = latest?.raceLog?.let { currentLog ->
                                        latest.participant?.let { currentParticipant ->
                                            "${currentLog.id}:${currentParticipant.memberUids.joinToString(",")}"
                                        }
                                    }
                                    if (latestKey != syncKey) break
                                }
                            }
                            is Response.Success -> {
                                failure = null
                                break
                            }
                            is Response.Loading -> Unit
                        }
                    }
                    failure?.let { _events.send(RaceDetailEvent.OperationFailed(it)) }
                } finally {
                    if (syncingKey == syncKey) syncingKey = null
                }
            }
        }
    }

    fun selectTab(tab: RaceTab) = selectedTab.update { tab }

    fun showChronicleSheet() = linkSheetVisible.update { true }
    fun dismissChronicleSheet() = linkSheetVisible.update { false }
    fun selectChronicle(id: String) = selectedChronicleId.update { id }

    fun createRaceChronicle(name: String) {
        if (linkingChronicle.value) return
        val current = (state.value as? ViewState.Show)?.value ?: return
        val race = current.race?.takeIf { it.cancellation == null } ?: return
        val participant = current.participant ?: return
        setLinking(true)
        viewModelScope.launch {
            try {
                when (val response = repository.createRaceLog(race, participant, name).first { it !is Response.Loading }) {
                    is Response.Success -> {
                        linkSheetVisible.value = false
                        _events.send(RaceDetailEvent.ChronicleCreated(response.data))
                    }
                    is Response.Failure -> _events.send(RaceDetailEvent.OperationFailed(response.error))
                    is Response.Loading -> Unit
                }
            } finally {
                setLinking(false)
            }
        }
    }

    fun attachSelectedChronicle() {
        if (linkingChronicle.value) return
        val current = (state.value as? ViewState.Show)?.value ?: return
        val race = current.race?.takeIf { it.cancellation == null } ?: return
        val participant = current.participant ?: return
        val logId = selectedChronicleId.value ?: return
        setLinking(true)
        viewModelScope.launch {
            try {
                when (val response = repository.attachLogToRace(logId, race, participant).first { it !is Response.Loading }) {
                    is Response.Success -> linkSheetVisible.value = false
                    is Response.Failure -> _events.send(RaceDetailEvent.OperationFailed(response.error))
                    is Response.Loading -> Unit
                }
            } finally {
                setLinking(false)
            }
        }
    }

    private fun setLinking(value: Boolean) { linkingChronicle.value = value }
}

internal fun eligibleLogsForRaceLink(logs: List<HitchLog>): List<HitchLog> =
    logs.filter { it.raceId.isBlank() && it.userId.isNotBlank() }

internal fun canOfferRaceChronicleLink(participant: Participant?, hasLoadedRaceLogs: Boolean, raceLog: HitchLog?): Boolean =
    participant != null && hasLoadedRaceLogs && raceLog == null
