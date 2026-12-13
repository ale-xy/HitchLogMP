package org.gmautostop.hitchlogmp.ui.races

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.gmautostop.hitchlogmp.domain.model.race.MyRace
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.ui.ViewState
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.Duration.Companion.minutes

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

internal class RaceDetailViewModel(raceId: String, repository: RaceRepository) : ViewModel() {
    private val selectedTab = MutableStateFlow(RaceTab.LEGEND)
    private val detail = combine(
        repository.observeRace(raceId),
        repository.observeMyParticipant(raceId),
        repository.observeCheckpoints(raceId),
        repository.observePublicParticipants(raceId),
        minuteTicks(),
        ::mapRaceDetail,
    )

    val state = combine(detail, selectedTab) { result, tab ->
        when (result) {
            is ViewState.Show -> ViewState.Show(result.value.copy(tab = tab))
            else -> result
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), ViewState.Loading)

    fun selectTab(tab: RaceTab) = selectedTab.update { tab }
}
