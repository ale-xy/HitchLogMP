package org.gmautostop.hitchlogmp.ui.races

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.gmautostop.hitchlogmp.loadTimeZoneDatabase
import org.gmautostop.hitchlogmp.domain.model.race.MyRace
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.ui.ViewState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class MyRacesViewModelTest {
    init { loadTimeZoneDatabase() }

    @Test
    fun statusChangesWithoutNewSnapshotAndSubscriptionStopsWithScreen() = runTest {
        val start = Instant.parse("2026-12-14T09:00:00Z")
        val race = Race(id = "r", status = RaceStatus.PUBLISHED, startAt = start)
        val races = MutableStateFlow<Response<List<MyRace>>>(Response.Success(listOf(MyRace(race, 7))))
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = MyRacesViewModel(races) { start - 1.minutes + testScheduler.currentTime.milliseconds }
        fun phase() = assertIs<ViewState.Show<MyRacesState>>(vm.state.value).value.upcoming.single().phase
        try {
            runCurrent()
            assertEquals(0, races.subscriptionCount.value)
            val collector = backgroundScope.launch { vm.state.collect {} }
            runCurrent()
            assertEquals(1, races.subscriptionCount.value)
            assertEquals(RacePhase.PUBLISHED, phase())
            advanceTimeBy(1.minutes)
            runCurrent()
            assertEquals(RacePhase.RUNNING, phase())
            collector.cancel()
            runCurrent()
            assertEquals(0, races.subscriptionCount.value)
        } finally {
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }
}
