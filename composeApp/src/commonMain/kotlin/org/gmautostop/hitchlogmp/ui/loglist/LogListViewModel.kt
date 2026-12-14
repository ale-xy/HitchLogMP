package org.gmautostop.hitchlogmp.ui.loglist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.data.AuthService
import org.gmautostop.hitchlogmp.data.FirestoreSyncTracker
import org.gmautostop.hitchlogmp.dateFormat
import org.gmautostop.hitchlogmp.domain.logic.chronicleTimeZone
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.race.MyRace
import org.gmautostop.hitchlogmp.ui.components.UiText
import org.gmautostop.hitchlogmp.ui.races.displayTitle
import org.gmautostop.hitchlogmp.domain.model.LogColor
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.toLocalDateTime
import org.gmautostop.hitchlogmp.ui.ViewState

/**
 * UI model for HitchLog with pre-formatted date strings.
 */
data class HitchLogUi(
    val id: String,
    val name: String,
    val formattedDate: String,
    val formattedStartDate: String? = null,
    val startDate: Timestamp? = null,
    val creationTime: Timestamp? = null,
    val color: LogColor = LogColor.BLUE,
    val raceTitle: UiText? = null,
)

/**
 * Sort criteria for chronicle list.
 */
enum class SortField {
    CREATION_DATE, RECORD_DATE, NAME
}

/**
 * Sort direction.
 */
enum class SortDirection {
    DESCENDING, ASCENDING
}

data class SortConfig(
    val field: SortField = SortField.CREATION_DATE,
    val direction: SortDirection = SortDirection.DESCENDING
)

/**
 * UI state for LogList screen combining logs and user authentication status.
 */
data class LogListUiState(
    val logsState: ViewState<List<HitchLogUi>>,
    val isAnonymousUser: Boolean,
    val hasPendingWrites: Boolean,
    val sortConfig: SortConfig = SortConfig()
)

/**
 * Maps domain HitchLog to UI model with formatted dates.
 */
fun HitchLog.toUi(raceTitle: UiText? = null): HitchLogUi {
    val timeZone = chronicleTimeZone
    val date = creationTime.toLocalDateTime(timeZone).date
    val startDateFormatted = startDate?.let {
        dateFormat.format(it.toLocalDateTime(timeZone).date)
    }
    return HitchLogUi(
        id = id,
        name = name,
        formattedDate = dateFormat.format(date),
        formattedStartDate = startDateFormatted,
        startDate = startDate,
        creationTime = creationTime,
        color = color,
        raceTitle = raceTitle,
    )
}

class LogListViewModel(
    repository: Repository,
    authService: AuthService,
    syncTracker: FirestoreSyncTracker,
    private val sortPreferences: SortPreferences,
    private val raceRepository: RaceRepository,
): ViewModel() {
    private val _logsState = MutableStateFlow<ViewState<List<HitchLogUi>>>(ViewState.Loading)
    private val _sortConfig = MutableStateFlow(sortPreferences.load())

    val state: StateFlow<LogListUiState> = combine(
        _logsState,
        authService.currentUser,
        syncTracker.hasPendingWrites,
        _sortConfig
    ) { logsState, user, hasPendingWrites, sortConfig ->
        val sortedState = when (logsState) {
            is ViewState.Show -> ViewState.Show(sortLogs(logsState.value, sortConfig))
            else -> logsState
        }
        LogListUiState(
            logsState = sortedState,
            isAnonymousUser = user?.isAnonymous == true,
            hasPendingWrites = hasPendingWrites,
            sortConfig = sortConfig
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LogListUiState(
            logsState = ViewState.Loading,
            isAnonymousUser = false,
            hasPendingWrites = false
        )
    )

    init {
        viewModelScope.launch {
            _logsState.value = ViewState.Loading

            combine(
                repository.getLogs().distinctUntilChanged(),
                raceRepository.observeMyRaceLogs().distinctUntilChanged(),
                raceRepository.observeMyRaces().distinctUntilChanged(),
            ) { personal, shared, myRaces ->
                mapChronicles(personal, shared, myRaces)
            }.collect { _logsState.value = it }
        }
    }

    fun updateSort(sortConfig: SortConfig) {
        _sortConfig.update { sortConfig }
        sortPreferences.save(sortConfig)
    }

    private fun sortLogs(logs: List<HitchLogUi>, config: SortConfig): List<HitchLogUi> {
        return when (config.field) {
            SortField.CREATION_DATE -> {
                val sorted = logs.sortedBy { it.creationTime?.seconds ?: 0L }
                if (config.direction == SortDirection.DESCENDING) sorted.reversed() else sorted
            }
            SortField.RECORD_DATE -> {
                val (withDate, withoutDate) = logs.partition { it.startDate != null }
                val sorted = withDate.sortedBy { it.startDate!!.seconds }
                val sortedWithDate = if (config.direction == SortDirection.DESCENDING) sorted.reversed() else sorted
                val sortedWithout = withoutDate.sortedByDescending { it.creationTime?.seconds ?: 0L }
                sortedWithDate + sortedWithout
            }
            SortField.NAME -> {
                val sorted = logs.sortedBy { it.name.lowercase() }
                if (config.direction == SortDirection.DESCENDING) sorted.reversed() else sorted
            }
        }
    }
}

internal fun mapChronicles(
    personal: Response<List<HitchLog>>,
    raceLogs: Response<List<HitchLog>>,
    races: Response<List<MyRace>>,
): ViewState<List<HitchLogUi>> = when (personal) {
    is Response.Loading -> ViewState.Loading
    is Response.Failure -> ViewState.Error(personal.error)
    is Response.Success -> {
        val raceTitleById = (races as? Response.Success)?.data.orEmpty().associate { it.race.id to it.race.displayTitle() }
        val allLogs = (personal.data + (raceLogs as? Response.Success)?.data.orEmpty()).distinctBy { it.id }
        ViewState.Show(allLogs.map { it.toUi(raceTitleById[it.raceId]) })
    }
}
