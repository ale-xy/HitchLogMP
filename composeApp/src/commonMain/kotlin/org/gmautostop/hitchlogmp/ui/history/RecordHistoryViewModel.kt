package org.gmautostop.hitchlogmp.ui.history

import org.gmautostop.hitchlogmp.domain.model.selectionText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.dateTimeFormat
import org.gmautostop.hitchlogmp.domain.history.computeRecordVersions
import org.gmautostop.hitchlogmp.domain.model.CurrentRecord
import org.gmautostop.hitchlogmp.domain.model.RecordVersion
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.timeFormatForDisplay
import org.gmautostop.hitchlogmp.ui.ViewState
import org.gmautostop.hitchlogmp.ui.chronicleTimeZone
import org.gmautostop.hitchlogmp.ui.races.observeChronicleAuthors

class RecordHistoryViewModel(
    private val repository: Repository,
    private val logId: String,
    private val recordId: String,
    races: RaceRepository,
) : ViewModel() {
    val crewNumbers = repository.historyNumbers(logId, races)

    val authors = repository.observeChronicleAuthors(logId, races)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val state: StateFlow<ViewState<List<RecordVersion>>>
        field = MutableStateFlow<ViewState<List<RecordVersion>>>(ViewState.Loading)

    val currentRecordUi: StateFlow<CurrentRecord?>
        field = MutableStateFlow<CurrentRecord?>(null)

    init {
        viewModelScope.launch {
            state.value = ViewState.Loading
            combine(
                repository.getRecordHistory(logId, recordId),
                repository.chronicleTimeZone(logId)
            ) { response, timeZone -> response to timeZone }
                .collect { (response, timeZone) ->
                    state.value = when (response) {
                        is Response.Loading -> ViewState.Loading
                        is Response.Failure -> ViewState.Error(response.error)
                        is Response.Success -> ViewState.Show(
                            computeRecordVersions(
                                entries = response.data,
                                timeZone = timeZone,
                                formatTime = { timeFormatForDisplay.format(it) },
                                formatEditedAt = { dateTimeFormat.format(it) }
                            ))
                    }
                }
        }
        viewModelScope.launch {
            repository.getRecord(logId, recordId)
                .collect { response ->
                    if (response is Response.Success) {
                        val data = response.data
                        currentRecordUi.value = CurrentRecord(
                            type = data.type,
                            formattedTime = timeFormatForDisplay.format(data.time),
                            text = listOf(data.selectionText, data.text).filter(String::isNotBlank).joinToString("\n"),
                            isDeleted = data.deleted,
                            marks = data.marks,
                        )
                    }
                }
        }
    }
}
