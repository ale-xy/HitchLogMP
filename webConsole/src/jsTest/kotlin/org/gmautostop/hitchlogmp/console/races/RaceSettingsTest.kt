package org.gmautostop.hitchlogmp.console.races

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.race.ArbiterInfo
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.model.race.InviteCodeOwner
import org.gmautostop.hitchlogmp.domain.model.race.Legend
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceCancellation
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class RaceSettingsTest {
    // 16.05.2026 09:00 and 17.05.2026 21:00 in Moscow
    private val start = Instant.parse("2026-05-16T06:00:00Z")
    private val controlEnd = Instant.parse("2026-05-17T18:00:00Z")
    private val beforeStart = Instant.parse("2026-05-01T00:00:00Z")
    private val finish = listOf(Checkpoint(id = "f", code = FINISH_CODE))

    private val draft = Race(
        id = "r1",
        name = "Парные гонки №186",
        status = RaceStatus.DRAFT,
        createdBy = "u1",
        startAt = start,
        controlEndsAt = controlEnd,
        arbiters = listOf("u1", "u2"),
        arbiterInfo = mapOf(
            "u1" to ArbiterInfo("Алексей Кричун", "+7 921 555-12-34"),
            "u2" to ArbiterInfo("Мария"),
        ),
        legend = Legend(controlTimeMinutes = 2000, safetyDeadline = controlEnd),
    )

    @Test
    fun draftWithFullLegendCanBePublished() {
        val view = draft.toSettingsView(finish, uid = "u1", now = beforeStart)
        assertEquals(RacePhase.DRAFT, view.phase)
        assertEquals(StatusAction.PUBLISH, view.action)
        assertEquals(emptyList(), view.missing)
        assertTrue(view.canDelete)
        assertEquals("16.05.2026", view.startDate)
        assertEquals(
            listOf(StepState.CURRENT, StepState.UPCOMING, StepState.UPCOMING, StepState.UPCOMING, StepState.UPCOMING),
            view.steps.map { it.state },
        )
        // Notes of the design: «старт 16.05 в 9:00», «конец КВП: 17.05 в 21:00».
        assertEquals(StepNote.Start("16.05", "9:00"), view.steps[2].note)
        assertEquals(StepNote.ControlEnd("17.05", "21:00"), view.steps[3].note)
        assertNull(view.steps[1].note)
    }

    @Test
    fun incompleteLegendBlocksPublishing() {
        val incomplete = draft.copy(startAt = null, legend = Legend())
        val view = incomplete.toSettingsView(emptyList(), uid = "u1", now = beforeStart)
        assertNull(view.action)
        assertEquals(
            listOf(LegendItem.START, LegendItem.FINISH, LegendItem.CONTROL_TIME, LegendItem.SAFETY_DEADLINE),
            view.missing,
        )
        // Checkpoints not loaded: the finish is not required.
        assertEquals(listOf(LegendItem.START, LegendItem.CONTROL_TIME, LegendItem.SAFETY_DEADLINE), incomplete.missingForPublish(null))
    }

    @Test
    fun closeOnlyWhileJudging() {
        val published = draft.copy(status = RaceStatus.PUBLISHED, legend = Legend())
        assertNull(published.toSettingsView(finish, "u1", beforeStart).action)
        assertNull(published.toSettingsView(finish, "u1", start).action)
        val judging = published.toSettingsView(finish, "u1", controlEnd)
        assertEquals(RacePhase.JUDGING, judging.phase)
        assertEquals(StatusAction.CLOSE, judging.action)
        assertEquals(emptyList(), judging.missing) // only drafts are checked
        assertEquals(
            listOf(StepState.DONE, StepState.DONE, StepState.DONE, StepState.CURRENT, StepState.UPCOMING),
            judging.steps.map { it.state },
        )
        val closed = draft.copy(status = RaceStatus.CLOSED).toSettingsView(finish, "u1", controlEnd)
        assertNull(closed.action)
        assertTrue(closed.canDelete)
    }

    @Test
    fun onlyTheCreatorCanRequestRaceDeletion() {
        assertFalse(draft.toSettingsView(finish, uid = "u2", now = beforeStart).canDelete)
        assertTrue(draft.copy(status = RaceStatus.PUBLISHED).toSettingsView(finish, uid = "u1", now = beforeStart).canDelete)
    }

    @Test
    fun creatorCanResumeCancellationAndDeleteAfterItFinishes() {
        val cancellingRace = draft.copy(cancellation = RaceCancellation.IN_PROGRESS)
        val pending = cancellingRace.toSettingsView(finish, "u1", controlEnd)
        assertEquals(RacePhase.CANCELLING, pending.phase)
        assertTrue(pending.canCancel)
        assertFalse(pending.canDelete)
        assertFalse(pending.canEditSettings)
        assertFalse(pending.canEnablePublicPage)

        val cancelled = draft.copy(cancellation = RaceCancellation.COMPLETED).toSettingsView(finish, "u1", controlEnd)
        assertEquals(RacePhase.CANCELLED, cancelled.phase)
        assertFalse(cancelled.canEditSettings)
        assertFalse(cancelled.canCancel)
        assertTrue(cancelled.canDelete)
        assertNull(cancelled.action)

        val deleting = draft.copy(deleting = true).toSettingsView(finish, "u1", beforeStart)
        assertFalse(deleting.canEditSettings)
        assertNull(deleting.action)
        assertTrue(deleting.canDelete)
    }

    @Test
    fun arbiterRows() {
        val rows = draft.toSettingsView(finish, "u1", beforeStart).arbiters
        assertEquals(
            listOf(
                ArbiterRow("u1", "Алексей Кричун", "АК", "+7 921 555-12-34"),
                ArbiterRow("u2", "Мария", "М", ""),
            ),
            rows,
        )
        assertEquals("?", initialsOf("  "))
        assertEquals("ЕС", initialsOf("егор смирнов петрович"))
    }

    // ----- store -----

    private val repository = FakeRaceRepository()
    private val profiles = FakeProfileRepository()
    private val navigated = mutableListOf<ConsoleRoute>()

    private fun TestScope.store(uid: String = "u1"): RaceSettingsStore {
        repository.race.value = Response.Success(draft)
        repository.checkpoints.value = Response.Success(finish)
        return RaceSettingsStore("r1", uid, repository, profiles, backgroundScope, navigated::add, flowOf(beforeStart))
    }

    private fun RaceSettingsStore.view() = (state.value.content as RaceSettingsContent.Loaded).view

    @Test
    fun showsTheRace() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        assertEquals(StatusAction.PUBLISH, store.view().action)

        repository.race.value = Response.Failure(AppError.NotFound)
        assertEquals(RaceSettingsContent.Error(ConsoleError.NotFound), store.state.value.content)
    }

    @Test
    fun publishAfterConfirmation() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.requestStatusChange(StatusAction.PUBLISH)
        assertEquals(SettingsDialog.ChangeStatus(StatusAction.PUBLISH), store.state.value.dialog)
        assertTrue(repository.calls.isEmpty())

        store.confirmStatusChange()
        assertEquals(listOf("setRaceStatus:r1:PUBLISHED"), repository.calls)
        assertNull(store.state.value.dialog)
        assertFalse(store.state.value.busy)
    }

    @Test
    fun failedWriteIsShown() = runTest(UnconfinedTestDispatcher()) {
        repository.writeResult = Response.Failure(AppError.NetworkError("Missing or insufficient permissions."))
        val store = store()
        store.requestStatusChange(StatusAction.PUBLISH)
        store.confirmStatusChange()
        assertEquals(ConsoleError.PermissionDenied, store.state.value.error)

        store.dismissError()
        assertNull(store.state.value.error)
    }

    @Test
    fun unexpectedDeleteFailureAllowsRetryWithoutNavigatingAway() = runTest(UnconfinedTestDispatcher()) {
        val gate = CompletableDeferred<Unit>()
        repository.gate = gate
        val store = store()
        store.requestDelete()
        store.confirmDelete()
        gate.completeExceptionally(IllegalStateException("Unexpected repository failure"))

        assertEquals(ConsoleError.Unexpected, store.state.value.error)
        assertFalse(store.state.value.busy)
        assertNull(store.state.value.dialog)
        assertTrue(navigated.isEmpty())

        repository.gate = null
        store.requestDelete()
        store.confirmDelete()
        assertNull(store.state.value.error)
        assertEquals(listOf<ConsoleRoute>(ConsoleRoute.Races), navigated)
    }

    @Test
    fun deleteGoesBackToTheList() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.confirmDelete() // no dialog — nothing happens
        assertTrue(repository.calls.isEmpty())

        store.requestDelete()
        store.confirmDelete()
        assertEquals(listOf("deleteRace:r1"), repository.calls)
        assertEquals(listOf<ConsoleRoute>(ConsoleRoute.Races), navigated)
    }

    @Test
    fun publicPageToggleSavesTheRace() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.setPublicPage(false) // unchanged
        assertTrue(repository.calls.isEmpty())

        store.setPublicPage(true)
        assertEquals(true, repository.updatedRaces.single().publicPage)
        assertEquals(draft.legend, repository.updatedRaces.single().legend)
    }

    @Test
    fun publicPageRequiresTheSameLegendAsRacePublication() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        repository.checkpoints.value = Response.Success(emptyList())

        assertNull(store.view().action)
        assertFalse(store.view().canEnablePublicPage)
        store.setPublicPage(true)
        assertTrue(repository.updatedRaces.isEmpty())

        repository.checkpoints.value = Response.Success(finish)
        assertEquals(StatusAction.PUBLISH, store.view().action)
        assertTrue(store.view().canEnablePublicPage)
        store.setPublicPage(true)
        assertTrue(repository.updatedRaces.single().publicPage)
    }

    @Test
    fun contactIsSavedOnLeavingTheFieldOnlyWhenChanged() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.onContactChange("u1", "+7 921 555-12-34 ")
        assertEquals("+7 921 555-12-34 ", store.state.value.contactDrafts["u1"])
        store.saveContact("u1")
        assertTrue(repository.calls.isEmpty())
        assertEquals(emptyMap(), store.state.value.contactDrafts)

        store.onContactChange("u2", " t.me/maria ")
        store.saveContact("u2")
        assertEquals(listOf("u2" to ArbiterInfo("Мария", "t.me/maria")), repository.arbiterInfos)
        assertEquals(emptyMap(), store.state.value.contactDrafts)
    }

    @Test
    fun removeArbiter() = runTest(UnconfinedTestDispatcher()) {
        store().removeArbiter("u2")
        assertEquals(listOf("removeArbiter:r1:u2"), repository.calls)
    }

    private fun RaceSettingsStore.addForm() = (state.value.dialog as SettingsDialog.AddArbiter).form

    @Test
    fun creatorCanAddSelfOnceWithoutOpeningTheCodeDialog() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        assertFalse(store.view().canAddSelfAsArbiter)
        store.addSelfAsArbiter()
        assertTrue(repository.calls.isEmpty())
        repository.race.value = Response.Success(draft.copy(arbiters = listOf("u2")))
        assertTrue(store.view().canAddSelfAsArbiter)
        store.addSelfAsArbiter()
        assertNull(store.state.value.dialog)
        assertTrue(profiles.lookups.isEmpty())
        repository.race.value = Response.Success(draft)
        store.addSelfAsArbiter()
        assertEquals(listOf("addArbiterByCode:r1:R4TA9KQX"), repository.calls)
    }

    @Test
    fun selfAdditionIsRestrictedToCreatorAndReportsFailures() = runTest(UnconfinedTestDispatcher()) {
        val other = store("u3")
        assertFalse(other.view().canAddSelfAsArbiter)
        other.addSelfAsArbiter()
        val creator = store()
        repository.race.value = Response.Success(draft.copy(arbiters = emptyList()))
        profiles.ownCode = Response.Failure(AppError.NotFound)
        creator.addSelfAsArbiter()
        assertEquals(ConsoleError.NotFound, creator.state.value.error)
        assertTrue(repository.calls.isEmpty())
        profiles.ownCode = Response.Success("R4TA9KQX")
        repository.addArbiterResult = Response.Failure(AppError.RaceRoleConflict(AppError.RaceRoleConflict.Role.PARTICIPANT))
        creator.addSelfAsArbiter()
        assertEquals(ConsoleError.AlreadyParticipant, creator.state.value.error)
        assertFalse(creator.state.value.busy)
    }

    @Test
    fun addArbiterByCodeWithContact() = runTest(UnconfinedTestDispatcher()) {
        profiles.codes = mapOf("r4ta-9kqx" to InviteCodeOwner("u3", "Егор Смирнов"))
        val store = store()
        store.openAddArbiter()
        assertFalse(store.addForm().canAdd)

        store.onCodeChange("r4ta-9kqx")
        store.findCode()
        assertEquals(InviteCodeOwner("u3", "Егор Смирнов"), store.addForm().found)
        assertTrue(store.addForm().canAdd)

        store.onNewArbiterContactChange(" @egor ")
        store.addArbiter()
        assertEquals(
            listOf("addArbiterByCode:r1:r4ta-9kqx", "updateArbiterInfo:r1:u3"),
            repository.calls,
        )
        assertEquals("u3" to ArbiterInfo("Егор Смирнов", "@egor"), repository.arbiterInfos.single())
        assertNull(store.state.value.dialog)
    }

    @Test
    fun addArbiterShowsExistingParticipantConflictInDialog() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        profiles.codes = mapOf("R4TA9KQX" to InviteCodeOwner("u3", "Иван"))
        repository.addArbiterResult = Response.Failure(AppError.RaceRoleConflict(AppError.RaceRoleConflict.Role.PARTICIPANT))
        store.openAddArbiter()
        store.onCodeChange("R4TA9KQX")
        store.findCode()
        store.addArbiter()

        assertEquals(
            "Это участник. Он не может быть арбитром",
            org.gmautostop.hitchlogmp.console.Strings.consoleError(requireNotNull(store.addForm().error)),
        )
        assertFalse(store.addForm().adding)
    }

    @Test
    fun addArbiterWithoutContactWritesOnlyTheArbiter() = runTest(UnconfinedTestDispatcher()) {
        profiles.codes = mapOf("R4TA9KQX" to InviteCodeOwner("u3", "Егор"))
        val store = store()
        store.openAddArbiter()
        store.onCodeChange("R4TA9KQX")
        store.findCode()
        store.addArbiter()
        assertEquals(listOf("addArbiterByCode:r1:R4TA9KQX"), repository.calls)
    }

    @Test
    fun unknownOrInvalidCode() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.openAddArbiter()
        store.onCodeChange("R4TA-9KQZ")
        store.findCode()
        assertTrue(store.addForm().notFound)
        assertFalse(store.addForm().canAdd)

        // Not a code at all: no request.
        store.onCodeChange("12")
        assertFalse(store.addForm().notFound) // typing clears it
        store.findCode()
        assertTrue(store.addForm().notFound)
        assertEquals(listOf("R4TA-9KQZ"), profiles.lookups)
    }

    @Test
    fun existingArbiterCannotBeAddedAgain() = runTest(UnconfinedTestDispatcher()) {
        profiles.codes = mapOf("R4TA9KQX" to InviteCodeOwner("u2", "Мария"))
        val store = store()
        store.openAddArbiter()
        store.onCodeChange("R4TA9KQX")
        store.findCode()
        assertTrue(store.addForm().alreadyArbiter)
        assertFalse(store.addForm().canAdd)
        store.addArbiter()
        assertTrue(repository.calls.isEmpty())
    }

    @Test
    fun codeTakenMeanwhileShowsNotFound() = runTest(UnconfinedTestDispatcher()) {
        profiles.codes = mapOf("R4TA9KQX" to InviteCodeOwner("u3", "Егор"))
        repository.addArbiterResult = Response.Failure(AppError.NotFound)
        val store = store()
        store.openAddArbiter()
        store.onCodeChange("R4TA9KQX")
        store.findCode()
        store.addArbiter()
        assertIs<SettingsDialog.AddArbiter>(store.state.value.dialog)
        assertTrue(store.addForm().notFound)
        assertNull(store.state.value.error)
    }
}
