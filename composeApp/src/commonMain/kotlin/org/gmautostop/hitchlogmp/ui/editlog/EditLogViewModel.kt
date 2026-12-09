package org.gmautostop.hitchlogmp.ui.editlog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.gmautostop.hitchlogmp.data.AuthService
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.logic.chronicleTimeZone
import org.gmautostop.hitchlogmp.domain.logic.deviceTimeZoneId
import org.gmautostop.hitchlogmp.domain.logic.searchTimeZoneIds
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.LogColor
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.lighthousegames.logging.logging

data class EditLogState(
    val log: HitchLog? = null,
    val isLoading: Boolean = true,
    val error: AppError? = null,
    val showDeleteDialog: Boolean = false,
    val isNewMode: Boolean = true,
    val isSaveEnabled: Boolean = false,
    /** Open time zone picker, or null when it is closed. */
    val timeZonePicker: TimeZonePickerState? = null,
)

/**
 * @param query Search text
 * @param results Zone ids matching [query]
 * @param selectedId Id the chronicle's times are shown in now (resolved, never null)
 * @param deviceId Device zone id ("пояс устройства" shortcut)
 */
data class TimeZonePickerState(
    val query: String = "",
    val results: List<String>,
    val selectedId: String,
    val deviceId: String,
)

sealed interface EditLogAction {
    data class OnNameChange(val name: String) : EditLogAction
    data class OnTeamChange(val team: String) : EditLogAction
    data class OnCommentChange(val comment: String) : EditLogAction
    data class OnColorChange(val color: LogColor) : EditLogAction
    data object OnTimeZoneClick : EditLogAction
    data class OnTimeZoneQueryChange(val query: String) : EditLogAction
    /** [timeZoneId] null — the device zone. */
    data class OnTimeZoneSelected(val timeZoneId: String?) : EditLogAction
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
    private val authService: AuthService
): ViewModel() {
    val state: StateFlow<EditLogState>
        field = MutableStateFlow(EditLogState(isNewMode = logId.isEmpty()))

    private val _events = Channel<EditLogEvent>()
    val events: Flow<EditLogEvent> = _events.receiveAsFlow()

    private var watchJob: Job? = null

    init {
        viewModelScope.launch {
            val userId = authService.currentUser.value?.id

            when {
                userId == null -> {
                    state.update { it.copy(isLoading = false, error = AppError.NotAuthenticated) }
                }
                logId.isEmpty() -> {
                    state.update { 
                        it.copy(
                            // New chronicles get the device zone; Moscow for races comes with stage 2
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

    private fun updateTeam(team: String) {
        state.value.log?.let { log ->
            state.update { it.copy(log = log.copy(team = team)) }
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
        state.update {
            it.copy(
                timeZonePicker = TimeZonePickerState(
                    results = searchTimeZoneIds(""),
                    selectedId = log.chronicleTimeZone.id,
                    deviceId = TimeZone.currentSystemDefault().id,
                )
            )
        }
    }

    private fun updateTimeZoneQuery(query: String) {
        state.update { current ->
            current.copy(
                timeZonePicker = current.timeZonePicker?.copy(
                    query = query,
                    results = searchTimeZoneIds(query)
                )
            )
        }
    }

    /**
     * Changes only the zone the chronicle is shown in: records keep their stored moments.
     * Saved together with the other fields on "Save".
     */
    private fun selectTimeZone(timeZoneId: String?) {
        state.value.log?.let { log ->
            state.update {
                it.copy(
                    log = log.copy(timeZone = timeZoneId ?: deviceTimeZoneId()),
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
