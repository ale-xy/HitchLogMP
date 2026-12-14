package org.gmautostop.hitchlogmp.ui.editlog

import org.gmautostop.hitchlogmp.ui.races.crewLabel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.time_zone_names_language
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import org.gmautostop.hitchlogmp.data.AuthService
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.logic.MOSCOW_TIME_ZONE_ID
import org.gmautostop.hitchlogmp.domain.logic.chronicleTimeZone
import org.gmautostop.hitchlogmp.domain.logic.deviceTimeZoneId
import org.gmautostop.hitchlogmp.domain.logic.timeZoneOrDevice
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.LogColor
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneNames
import org.gmautostop.hitchlogmp.ui.timezone.QuickChoice
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneGroup
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneMatch
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneOption
import org.gmautostop.hitchlogmp.ui.timezone.buildTimeZoneOptions
import org.gmautostop.hitchlogmp.ui.timezone.fallbackZoneName
import org.gmautostop.hitchlogmp.ui.timezone.formatTimeZoneShort
import org.gmautostop.hitchlogmp.ui.timezone.groupTimeZoneOptions
import org.gmautostop.hitchlogmp.ui.timezone.quickChoices
import org.gmautostop.hitchlogmp.ui.timezone.searchTimeZones
import org.gmautostop.hitchlogmp.ui.timezone.timeZoneOptionOf
import org.jetbrains.compose.resources.getString
import org.lighthousegames.logging.logging
import kotlin.time.Clock
import kotlin.time.Instant

data class EditLogState(
    val log: HitchLog? = null,
    val isLoading: Boolean = true,
    val error: AppError? = null,
    val showDeleteDialog: Boolean = false,
    val isNewMode: Boolean = true,
    val isSaveEnabled: Boolean = false,
    /** The chronicle's zone for the settings row: "Москва, UTC+03:00"; empty until resolved. */
    val timeZoneLabel: String = "",
    /** The chronicle's zone is the device zone: the row adds "как на устройстве". */
    val isDeviceTimeZone: Boolean = false,
    /** Open time zone picker, or null when it is closed. */
    val timeZonePicker: TimeZonePickerState? = null,
    val raceName: String? = null,
    val raceCrewLabel: String? = null,
) {
    val isRaceChronicle: Boolean get() = log?.isRaceLog == true
}

/**
 * @param query Search text
 * @param selectedId Zone the chronicle's times are shown in now (resolved, never null)
 * @param deviceId Device zone id
 * @param openedAt When the picker opened: offsets are computed for this moment
 * @param quickChoices Shortcuts shown with an empty query
 * @param groups All zones by region, shown with an empty query
 * @param results Search results for a non-empty [query]
 * @param isLoading True while zone names are being resolved
 */
data class TimeZonePickerState(
    val query: String = "",
    val selectedId: String,
    val deviceId: String,
    val openedAt: Instant,
    val quickChoices: List<QuickChoice> = emptyList(),
    val groups: List<TimeZoneGroup> = emptyList(),
    val results: List<TimeZoneMatch> = emptyList(),
    val isLoading: Boolean = true,
)

sealed interface EditLogAction {
    data class OnNameChange(val name: String) : EditLogAction
    data class OnTeamChange(val team: String) : EditLogAction
    data class OnCommentChange(val comment: String) : EditLogAction
    data class OnColorChange(val color: LogColor) : EditLogAction
    data object OnTimeZoneClick : EditLogAction
    data class OnTimeZoneQueryChange(val query: String) : EditLogAction
    data class OnTimeZoneSelected(val timeZoneId: String) : EditLogAction
    data object OnDismissTimeZonePicker : EditLogAction
    data object OnSaveClick : EditLogAction
    data object OnDeleteClick : EditLogAction
    data object OnShowDeleteDialog : EditLogAction
    data object OnDismissDeleteDialog : EditLogAction
}

sealed interface EditLogEvent {
    data object NavigateBack : EditLogEvent
    data class NavigateToLog(val logId: String) : EditLogEvent
}

class EditLogViewModel(
    private val logId: String,
    private val repository: Repository,
    private val raceRepository: RaceRepository,
    private val authService: AuthService,
    private val timeZoneNames: TimeZoneNames,
    /**
     * Language of zone names and of their alphabetical order: the UI language. It is the string
     * resource `time_zone_names_language`, resolved like every other string, so a device locale
     * without a translation (English) still gets the default resources — Russian names.
     * When adding a UI language (values-xx), translate this resource to that language's tag.
     */
    private val timeZoneNamesLanguage: suspend () -> String = { getString(Res.string.time_zone_names_language) },
): ViewModel() {
    val state: StateFlow<EditLogState>
        field = MutableStateFlow(EditLogState(isNewMode = logId.isEmpty()))

    private val _events = Channel<EditLogEvent>()
    val events: Flow<EditLogEvent> = _events.receiveAsFlow()

    private var watchJob: Job? = null
    private var raceMetadataJob: Job? = null

    /** All picker options, built when the picker opens (zone names take a few hundred platform calls). */
    private var timeZoneOptions: List<TimeZoneOption> = emptyList()

    init {
        // Keep the settings row label in sync with the chronicle's zone
        viewModelScope.launch {
            state.map { it.log?.timeZone to (it.log != null) }
                .distinctUntilChanged()
                .collect { (timeZoneId, hasLog) ->
                    if (!hasLog) return@collect
                    val zone = timeZoneOrDevice(timeZoneId)
                    val label = formatTimeZoneShort(zone, timeZoneNames, timeZoneNamesLanguage(), Clock.System.now())
                    state.update { it.copy(timeZoneLabel = label, isDeviceTimeZone = zone.id == TimeZone.currentSystemDefault().id) }
                }
        }

        viewModelScope.launch {
            val userId = authService.currentUser.value?.id

            when {
                userId == null -> {
                    state.update { it.copy(isLoading = false, error = AppError.NotAuthenticated) }
                }
                logId.isEmpty() -> {
                    state.update { 
                        it.copy(
                            // Personal chronicles use the device zone; race chronicles are created by RaceRepository in the race zone.
                            log = HitchLog(userId = userId, timeZone = deviceTimeZoneId()),
                            isLoading = false,
                            isNewMode = true
                        )
                    }
                }
                else -> {
                    watchJob = viewModelScope.launch {
                        repository.getLog(logId).distinctUntilChanged().collect { response ->
                            when (response) {
                                is Response.Loading -> {
                                    state.update { it.copy(isLoading = true) }
                                }
                                is Response.Success -> {
                                    state.update { 
                                        it.copy(
                                            log = response.data,
                                            isLoading = false,
                                            isNewMode = false,
                                            isSaveEnabled = response.data.name.trim().isNotEmpty()
                                        )
                                    }
                                    if (response.data.isRaceLog) watchRaceMetadata(response.data.raceId, response.data.participantId)
                                    else {
                                        raceMetadataJob?.cancel()
                                        state.update { it.copy(raceName = null, raceCrewLabel = null) }
                                    }
                                }
                                is Response.Failure -> {
                                    logger.e { response.error.displayMessage }
                                    state.update { 
                                        it.copy(
                                            isLoading = false,
                                            error = response.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun onAction(action: EditLogAction) {
        when (action) {
            is EditLogAction.OnNameChange -> updateName(action.name)
            is EditLogAction.OnTeamChange -> updateTeam(action.team)
            is EditLogAction.OnCommentChange -> updateComment(action.comment)
            is EditLogAction.OnColorChange -> updateColor(action.color)
            is EditLogAction.OnTimeZoneClick -> openTimeZonePicker()
            is EditLogAction.OnTimeZoneQueryChange -> updateTimeZoneQuery(action.query)
            is EditLogAction.OnTimeZoneSelected -> selectTimeZone(action.timeZoneId)
            is EditLogAction.OnDismissTimeZonePicker -> {
                state.update { it.copy(timeZonePicker = null) }
            }
            is EditLogAction.OnSaveClick -> saveLog()
            is EditLogAction.OnDeleteClick -> deleteLog()
            is EditLogAction.OnShowDeleteDialog -> {
                state.update { it.copy(showDeleteDialog = true) }
            }
            is EditLogAction.OnDismissDeleteDialog -> {
                state.update { it.copy(showDeleteDialog = false) }
            }
        }
    }

    private fun updateName(name: String) {
        state.value.log?.let { log ->
            state.update {
                it.copy(
                    log = log.copy(name = name),
                    isSaveEnabled = name.trim().isNotEmpty()
                )
            }
        }
    }

    private fun watchRaceMetadata(raceId: String, participantId: String?) {
        raceMetadataJob?.cancel()
        raceMetadataJob = viewModelScope.launch {
            combine(raceRepository.observeRace(raceId), raceRepository.observeMyParticipant(raceId)) { race, participant -> race to participant }
                .collect { (race, participant) ->
                    val crew = (participant as? Response.Success)?.data
                        ?.takeIf { it.id == participantId }
                    state.update {
                        it.copy(
                            raceName = (race as? Response.Success)?.data?.name,
                            raceCrewLabel = crew?.crewLabel(),
                        )
                    }
                }
        }
    }

    private fun updateTeam(team: String) {
        state.update { current ->
            val log = current.log
            if (log == null || log.isRaceLog) current else current.copy(log = log.copy(team = team))
        }
    }

    private fun updateComment(comment: String) {
        state.value.log?.let { log ->
            state.update { it.copy(log = log.copy(comment = comment)) }
        }
    }

    private fun updateColor(color: LogColor) {
        state.value.log?.let { log ->
            state.update { it.copy(log = log.copy(color = color)) }
        }
    }

    private fun openTimeZonePicker() {
        val log = state.value.log ?: return
        if (log.isRaceLog) return
        val selectedId = log.chronicleTimeZone.id
        val deviceId = TimeZone.currentSystemDefault().id
        val openedAt = Clock.System.now()
        state.update {
            it.copy(timeZonePicker = TimeZonePickerState(selectedId = selectedId, deviceId = deviceId, openedAt = openedAt))
        }
        viewModelScope.launch {
            val language = timeZoneNamesLanguage()
            val (options, choices) = withContext(Dispatchers.Default) {
                fun optionOf(id: String) = timeZoneOptionOf(id, timeZoneNames, language, openedAt)
                    ?: TimeZoneOption(id, fallbackZoneName(id), UtcOffset.ZERO)
                buildTimeZoneOptions(
                    ids = TimeZone.availableZoneIds,
                    names = timeZoneNames,
                    languageTag = language,
                    now = openedAt,
                    selectedId = selectedId,
                    preferredIds = listOf(deviceId, MOSCOW_TIME_ZONE_ID),
                ) to quickChoices(optionOf(selectedId), optionOf(deviceId), optionOf(MOSCOW_TIME_ZONE_ID))
            }
            timeZoneOptions = options
            val groups = withContext(Dispatchers.Default) { groupTimeZoneOptions(options) }
            state.update { current ->
                val picker = current.timeZonePicker ?: return@update current
                current.copy(
                    timeZonePicker = picker.copy(
                        quickChoices = choices,
                        groups = groups,
                        results = searchTimeZones(options, picker.query),
                        isLoading = false
                    )
                )
            }
        }
    }

    private fun updateTimeZoneQuery(query: String) {
        state.update { current ->
            val picker = current.timeZonePicker ?: return@update current
            current.copy(
                timeZonePicker = picker.copy(
                    query = query,
                    results = searchTimeZones(timeZoneOptions, query)
                )
            )
        }
    }

    /**
     * Changes only the zone the chronicle is shown in: records keep their stored moments.
     * Saved together with the other fields on "Save".
     */
    private fun selectTimeZone(timeZoneId: String) {
        state.value.log?.let { log ->
            if (log.isRaceLog) return
            state.update {
                it.copy(
                    // The device zone is stored by name; an unnamed system zone (JS without zone data) is not
                    log = log.copy(
                        timeZone = if (timeZoneId == TimeZone.currentSystemDefault().id) deviceTimeZoneId() else timeZoneId
                    ),
                    timeZonePicker = null
                )
            }
        }
    }

    private fun saveLog() {
        val log = state.value.log ?: return
        val isNewLog = log.id.isEmpty()
        
        viewModelScope.launch {
            state.update { it.copy(isLoading = true) }
            
            val flow = if (isNewLog) {
                repository.addLog(log)
            } else {
                repository.updateLog(log)
            }
            
            flow.collect { response ->
                when (response) {
                    is Response.Loading -> Unit
                    is Response.Success -> {
                        if (isNewLog) {
                            _events.send(EditLogEvent.NavigateToLog(response.data))
                        } else {
                            _events.send(EditLogEvent.NavigateBack)
                        }
                    }
                    is Response.Failure -> {
                        logger.e { response.error.displayMessage }
                        state.update { 
                            it.copy(
                                isLoading = false,
                                error = response.error
                            )
                        }
                    }
                }
            }
        }
    }

    private fun deleteLog() {
        val log = state.value.log ?: return
        
        // Cancel the snapshot listener before deleting so Firestore's local "document
        // doesn't exist" snapshot doesn't race with the delete confirmation.
        watchJob?.cancel()
        
        viewModelScope.launch {
            state.update { it.copy(isLoading = true, showDeleteDialog = false) }
            
            repository.deleteLog(log.id).collect { response ->
                when (response) {
                    is Response.Loading -> Unit
                    is Response.Success -> {
                        _events.send(EditLogEvent.NavigateBack)
                    }
                    is Response.Failure -> {
                        logger.e { response.error.displayMessage }
                        state.update { 
                            it.copy(
                                isLoading = false,
                                error = response.error
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        val logger = logging()
    }
}
