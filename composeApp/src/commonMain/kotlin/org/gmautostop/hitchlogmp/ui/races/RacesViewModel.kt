package org.gmautostop.hitchlogmp.ui.races

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import org.gmautostop.hitchlogmp.domain.logic.effectiveStatus
import org.gmautostop.hitchlogmp.domain.logic.groupMyRaces
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.MyRace
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.ui.ViewState

data class MyRacesState(val upcoming: List<MyRace> = emptyList(), val past: List<MyRace> = emptyList())
data class RaceDetailState(
    val race: Race,
    val participant: Participant?,
    val checkpoints: List<Checkpoint>,
    val participants: List<PublicParticipant>,
    val phase: RacePhase,
)

internal fun mapMyRaces(response: Response<List<MyRace>>, now: kotlin.time.Instant): ViewState<MyRacesState> = when (response) {
    is Response.Loading -> ViewState.Loading
    is Response.Failure -> ViewState.Error(response.error)
    is Response.Success -> groupMyRaces(response.data, now).let { ViewState.Show(MyRacesState(it.upcoming, it.past)) }
}

internal fun mapRaceDetail(
    race: Response<Race>,
    participant: Response<Participant?>,
    checkpoints: Response<List<Checkpoint>>,
    participants: Response<List<PublicParticipant>>,
    now: kotlin.time.Instant,
): ViewState<RaceDetailState> {
    listOf(race, participant, checkpoints, participants).filterIsInstance<Response.Failure<*>>().firstOrNull()?.let {
        return ViewState.Error(it.error)
    }
    if (listOf(race, participant, checkpoints, participants).any { it is Response.Loading }) return ViewState.Loading
    val loadedRace = (race as Response.Success).data
    return ViewState.Show(RaceDetailState(loadedRace, (participant as Response.Success).data,
        (checkpoints as Response.Success).data, (participants as Response.Success).data,
        effectiveStatus(loadedRace, now)))
}

class RacesViewModel(private val repository: RaceRepository) : ViewModel() {
    val races: StateFlow<ViewState<MyRacesState>> = MutableStateFlow<ViewState<MyRacesState>>(ViewState.Loading).also { state ->
        viewModelScope.launch {
            combine(repository.observeMyRaces(), flow {
                while (true) { emit(Clock.System.now()); delay(1.minutes) }
            }) { response, now -> response to now }.collectLatest { (response, now) ->
                state.value = mapMyRaces(response, now)
            }
        }
    }

    fun observeRace(raceId: String): Flow<ViewState<RaceDetailState>> =
            combine(
                repository.observeRace(raceId), repository.observeMyParticipant(raceId),
                repository.observeCheckpoints(raceId), repository.observePublicParticipants(raceId),
                flow { while (true) { emit(Clock.System.now()); delay(1.minutes) } }
            ) { race, me, checkpoints, participants, now -> mapRaceDetail(race, me, checkpoints, participants, now) }
}
