package org.gmautostop.hitchlogmp.console.races

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.race.ArbiterInfo
import org.gmautostop.hitchlogmp.domain.model.race.Legend
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceKind
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class RaceListTest {
    // 16.05.2026 09:00 in Moscow (UTC+3)
    private val start = Instant.parse("2026-05-16T06:00:00Z")
    private val beforeStart = Instant.parse("2026-05-01T00:00:00Z")

    private fun race(id: String, status: RaceStatus = RaceStatus.PUBLISHED, startAt: Instant? = start) = Race(
        id = id,
        number = 185,
        name = " Парные гонки ",
        status = status,
        startAt = startAt,
        arbiters = listOf("a1", "a2", "a3"),
        arbiterInfo = mapOf("a1" to ArbiterInfo("Алексей Кричун"), "a2" to ArbiterInfo("  "), "a3" to ArbiterInfo("Мария")),
        legend = Legend(controlTimeMinutes = 600),
    )

    @Test
    fun raceMapsToListItemInMoscowTime() {
        val item = race("r1").toRaceListItem(beforeStart)
        assertEquals(
            RaceListItem(
                id = "r1",
                number = 185,
                name = "Парные гонки",
                start = "16.05.2026 09:00",
                startDate = "16.05.2026",
                phase = RacePhase.PUBLISHED,
                arbiters = listOf("Алексей Кричун", "Мария"),
            ),
            item,
        )
    }

    @Test
    fun phaseFollowsTheClock() {
        assertEquals(RacePhase.RUNNING, race("r1").toRaceListItem(start).phase)
        assertEquals(RacePhase.DRAFT, race("r1", RaceStatus.DRAFT).toRaceListItem(start).phase)
        assertNull(race("r1", RaceStatus.DRAFT, startAt = null).toRaceListItem(start).start)
    }

    @Test
    fun filters() {
        val items = listOf(race("a"), race("c", RaceStatus.CLOSED), race("d", RaceStatus.DRAFT)).map { it.toRaceListItem(beforeStart) }
        assertEquals(listOf("a", "c", "d"), items.filteredBy(RaceFilter.ALL).map { it.id })
        assertEquals(listOf("a", "d"), items.filteredBy(RaceFilter.ACTIVE).map { it.id })
        assertEquals(listOf("c"), items.filteredBy(RaceFilter.ARCHIVE).map { it.id })
    }

    @Test
    fun responseMapsToState() {
        assertEquals(RaceListState.Loading, Response.Loading<List<Race>>().toRaceListState(start))
        assertEquals(RaceListState.Loaded(emptyList()), Response.Success(emptyList<Race>()).toRaceListState(start))
        assertEquals(
            RaceListState.Error(ConsoleError.PermissionDenied),
            Response.Failure<List<Race>>(AppError.NetworkError("Missing or insufficient permissions.")).toRaceListState(start),
        )
    }

    @Test
    fun newRaceFormValidation() {
        assertEquals(NewRaceError.NumberOrNameRequired, NewRaceForm().toRace().errorOf())
        assertEquals(NewRaceError.InvalidNumber, NewRaceForm(number = "18a").toRace().errorOf())
        assertEquals(NewRaceError.InvalidNumber, NewRaceForm(number = "0").toRace().errorOf())
        assertEquals(NewRaceError.InvalidDate, NewRaceForm(number = "186", date = "2026-05-16").toRace().errorOf())

        val race = NewRaceForm(number = " 186 ", name = " Парные ", kind = RaceKind.SOLO, date = "16.05.2026").toRace().getOrThrow()
        assertEquals(186, race.number)
        assertEquals("Парные", race.name)
        assertEquals(RaceKind.SOLO, race.kind)
        assertEquals("Europe/Moscow", race.timeZone)
        // Date only: 00:00 of that day in Moscow.
        assertEquals(Instant.parse("2026-05-15T21:00:00Z"), race.startAt)

        val nameOnly = NewRaceForm(name = "Тренировка").toRace().getOrThrow()
        assertNull(nameOnly.number)
        assertNull(nameOnly.startAt)
    }

    private fun Result<Race>.errorOf(): NewRaceError? = (exceptionOrNull() as? NewRaceException)?.error

    private val repository = FakeRaceRepository()
    private val navigated = mutableListOf<ConsoleRoute>()

    private fun TestScope.store() = RaceListStore(repository, backgroundScope, navigated::add, now = { flowOf(beforeStart) })

    @Test
    fun observesManagedRaces() = runTest(UnconfinedTestDispatcher()) {
        repository.managedRaces.value = Response.Success(listOf(race("r1")))
        val state = store().observe().first()
        assertEquals(listOf("r1"), (state as RaceListState.Loaded).items.map { it.id })
    }

    @Test
    fun createOpensSettingsOfTheNewRace() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.openNewRace()
        store.onNumberChange("186")
        store.onKindChange(RaceKind.SOLO)
        store.create()

        assertEquals(listOf<ConsoleRoute>(ConsoleRoute.RaceSettings("new-id")), navigated)
        assertNull(store.newRace.value)
        assertEquals(186, repository.createdRaces.single().number)
        assertEquals(RaceKind.SOLO, repository.createdRaces.single().kind)
    }

    @Test
    fun invalidFormIsNotSent() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.openNewRace()
        store.create()
        assertEquals(NewRaceError.NumberOrNameRequired, store.newRace.value?.error)
        assertTrue(repository.calls.isEmpty())

        // Typing clears the error.
        store.onNameChange("Тренировка")
        assertNull(store.newRace.value?.error)
    }

    @Test
    fun failedCreateKeepsTheDialogWithError() = runTest(UnconfinedTestDispatcher()) {
        repository.createResult = Response.Failure(AppError.NetworkError("Missing or insufficient permissions."))
        val store = store()
        store.openNewRace()
        store.onNumberChange("186")
        store.create()

        assertEquals(NewRaceError.Failed(ConsoleError.PermissionDenied), store.newRace.value?.error)
        assertEquals(false, store.newRace.value?.inProgress)
        assertTrue(navigated.isEmpty())
    }

    @Test
    fun unexpectedCreateFailureAllowsRetry() = runTest(UnconfinedTestDispatcher()) {
        val gate = CompletableDeferred<Unit>()
        repository.gate = gate
        val store = store()
        store.openNewRace()
        store.onNumberChange("186")
        store.create()
        gate.completeExceptionally(IllegalStateException("Unexpected repository failure"))

        assertEquals(NewRaceError.Failed(ConsoleError.Unexpected), store.newRace.value?.error)
        assertEquals("186", store.newRace.value?.number)
        assertEquals(false, store.newRace.value?.inProgress)
        assertTrue(navigated.isEmpty())

        repository.gate = null
        store.create()
        assertNull(store.newRace.value)
        assertEquals(listOf<ConsoleRoute>(ConsoleRoute.RaceSettings("new-id")), navigated)
    }

    @Test
    fun dialogCannotBeClosedOrEditedWhileCreating() = runTest(UnconfinedTestDispatcher()) {
        val gate = CompletableDeferred<Unit>()
        repository.gate = gate
        val store = store()
        store.openNewRace()
        store.onNumberChange("186")
        store.create()
        assertEquals(true, store.newRace.value?.inProgress)

        store.closeNewRace()
        store.onNumberChange("999")
        assertEquals("186", store.newRace.value?.number)

        gate.complete(Unit)
        assertNull(store.newRace.value)
    }
}
