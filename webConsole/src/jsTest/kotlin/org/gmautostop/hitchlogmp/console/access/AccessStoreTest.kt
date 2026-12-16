package org.gmautostop.hitchlogmp.console.access

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.gmautostop.hitchlogmp.console.races.ConsoleError
import org.gmautostop.hitchlogmp.console.races.FakeRaceRepository
import org.gmautostop.hitchlogmp.console.races.FakeRoleRepository
import org.gmautostop.hitchlogmp.console.session.FakeConsoleAuth
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.test.Test
import kotlin.test.assertEquals

class AccessStoreTest {
    private val race = Race(id = "r1", createdBy = "other", arbiters = listOf("u1"))
    private val denied = Response.Failure<Boolean>(AppError.NetworkError("Missing or insufficient permissions."))

    @Test
    fun organizerGetsInWithoutRaces() {
        assertEquals(AccessState.Granted(isOrganizer = true), accessStateOf(Response.Success(true), Response.Success(emptyList())))
        // Races not loaded yet: the role is enough.
        assertEquals(AccessState.Granted(isOrganizer = true), accessStateOf(Response.Success(true), Response.Loading()))
    }

    @Test
    fun arbiterGetsInWithoutRole() {
        assertEquals(AccessState.Granted(isOrganizer = false, managedRaces = listOf(race)), accessStateOf(Response.Success(false), Response.Success(listOf(race))))
        // The role could not be read, races are enough.
        assertEquals(AccessState.Granted(isOrganizer = false, managedRaces = listOf(race)), accessStateOf(denied, Response.Success(listOf(race))))
    }

    @Test
    fun nobodyElseGetsIn() {
        assertEquals(AccessState.Denied, accessStateOf(Response.Success(false), Response.Success(emptyList())))
    }

    @Test
    fun waitsForBothAnswers() {
        assertEquals(AccessState.Loading, accessStateOf(Response.Loading(), Response.Success(emptyList())))
        assertEquals(AccessState.Loading, accessStateOf(Response.Success(false), Response.Loading()))
    }

    @Test
    fun failureWithoutGrantIsAnError() {
        assertEquals(
            AccessState.Error(ConsoleError.PermissionDenied),
            accessStateOf(denied, Response.Success(emptyList())),
        )
        assertEquals(
            AccessState.Error(ConsoleError.Other("offline")),
            accessStateOf(Response.Success(false), Response.Failure(AppError.NetworkError("offline"))),
        )
    }

    @Test
    fun noDecisionUntilRepositoriesSeeTheUser() = runTest(UnconfinedTestDispatcher()) {
        val auth = FakeConsoleAuth()
        val roles = FakeRoleRepository()
        val races = FakeRaceRepository()
        val store = AccessStore(auth, roles, races)
        val states = mutableListOf<AccessState>()
        backgroundScope.launch { store.observe("u1").toList(states) }

        // Repositories still see nobody (signed-out answers): no «Нет доступа» yet.
        assertEquals(emptyList(), states)

        auth.repositoryUserIdsFlow.value = "u1"
        assertEquals(AccessState.Denied, states.last())

        races.managedRaces.value = Response.Success(listOf(race))
        assertEquals(AccessState.Granted(isOrganizer = false, managedRaces = listOf(race)), states.last())

        roles.organizer.value = Response.Success(true)
        assertEquals(AccessState.Granted(isOrganizer = true, managedRaces = listOf(race)), states.last())
    }
}
