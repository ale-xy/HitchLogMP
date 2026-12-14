package org.gmautostop.hitchlogmp.console.participants

import org.gmautostop.hitchlogmp.console.Strings
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.gmautostop.hitchlogmp.console.races.ConsoleError
import org.gmautostop.hitchlogmp.console.races.FakeProfileRepository
import org.gmautostop.hitchlogmp.console.races.FakeRaceRepository
import org.gmautostop.hitchlogmp.console.races.toConsoleError
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.race.ChronicleMode
import org.gmautostop.hitchlogmp.domain.model.race.CrewMember
import org.gmautostop.hitchlogmp.domain.model.race.InviteCodeOwner
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.ParticipantContact
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.Sex
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ParticipantsStoreTest {
    private val race = Race(id = "r1", name = "Test №42", createdBy = "u1")
    private val repo = FakeRaceRepository()
    private val profiles = FakeProfileRepository()

    private fun TestScope.store() = ParticipantsStore(
        raceId = "r1",
        uid = "u1",
        raceRepository = repo,
        profileRepository = profiles,
        scope = backgroundScope,
        navigate = {},
        now = flowOf(Instant.parse("2026-01-01T00:00:00Z")),
    )

    private fun TestScope.prepare(participants: List<Participant> = emptyList()): ParticipantsStore {
        repo.race.value = Response.Success(race)
        repo.participants.value = Response.Success(participants)
        repo.publicParticipants.value = Response.Success(emptyList())
        repo.participantContact.value = Response.Success(null)
        repo.calls.clear()
        repo.savedParticipants.clear()
        repo.savedContacts.clear()
        repo.participantResult = Response.Success("p-new")
        repo.contactResult = Response.Success(Unit)
        repo.writeResult = Response.Success(Unit)
        repo.linkResult = Response.Success(Unit)
        profiles.codes = emptyMap()
        profiles.lookupFailure = null
        profiles.lookups.clear()
        profiles.lookupGate = null
        return store()
    }

    @Test
    fun loadsParticipantRowsAndReportsRaceReadFailure() = runTest(UnconfinedTestDispatcher()) {
        val store = prepare(listOf(crew("p1", 1)))
        val loaded = assertIs<ParticipantsContent.Loaded>(store.state.value.content)
        assertEquals(listOf(1), loaded.rows.map { it.number })

        repo.race.value = Response.Failure(AppError.NotFound)
        assertEquals(ParticipantsContent.Error(ConsoleError.NotFound), store.state.value.content)
    }

    @Test
    fun validatesDuplicateCrewNumberInTheStore() = runTest(UnconfinedTestDispatcher()) {
        val store = prepare(listOf(crew("p1", 7)))
        store.openCrewNew()
        store.onCrewNumberChange("7")
        val form = (store.state.value.dialog as ParticipantsDialog.CrewNew).form
        assertEquals(org.gmautostop.hitchlogmp.console.Strings.crewNumberTaken, form.numberError)
        assertFalse(form.canSave)
    }

    @Test
    fun dialogDefaultsUseTheCombinedLoadedContent() = runTest(UnconfinedTestDispatcher()) {
        val store = prepare(listOf(crew("p1", 11)))

        store.openCrewNew()
        assertEquals("12", (store.state.value.dialog as ParticipantsDialog.CrewNew).form.number)

        store.openPublish()
        assertEquals(1, (store.state.value.dialog as ParticipantsDialog.Publish).data.crewCount)
    }

    @Test
    fun failedParticipantWriteIsSurfacedToTheUi() = runTest(UnconfinedTestDispatcher()) {
        val store = prepare()
        repo.participantResult = Response.Failure(AppError.NetworkError("Missing or insufficient permissions."))
        store.openCrewNew()
        store.onLeaderNameChange("Leader")
        store.onFollowerNameChange("Follower")
        store.confirmCrewNew()
        advanceUntilIdle()

        assertEquals(ConsoleError.PermissionDenied, store.state.value.error)
        assertFalse((store.state.value.dialog as ParticipantsDialog.CrewNew).form.saving)
    }

    @Test
    fun changingCodeAfterFindClearsPendingLinkRequest() = runTest(UnconfinedTestDispatcher()) {
        val store = prepare()
        profiles.codes = mapOf("ABCD2345" to InviteCodeOwner("account-1", "Account One"))
        store.openCrewNew()
        store.onLeaderNameChange("Leader")
        store.onFollowerNameChange("Follower")
        store.onLeaderCodeChange("abcd-2345")
        store.findLeaderCode()
        advanceUntilIdle()

        var form = (store.state.value.dialog as ParticipantsDialog.CrewNew).form
        assertEquals(listOf("ABCD2345"), profiles.lookups)
        assertEquals("Account One", form.leader.found?.displayName)
        store.linkLeaderCode()
        assertTrue((store.state.value.dialog as ParticipantsDialog.CrewNew).form.leader.linkRequested)

        store.onLeaderCodeChange("JKMN-2345")
        form = (store.state.value.dialog as ParticipantsDialog.CrewNew).form
        assertFalse(form.leader.linkRequested)
        assertNull(form.leader.found)
        assertEquals("JKMN2345", form.leaderCodeNormalized)
    }

    @Test
    fun deferredLinkRunsAfterNewCrewIsCreated() = runTest(UnconfinedTestDispatcher()) {
        val store = prepare()
        profiles.codes = mapOf("ABCD2345" to InviteCodeOwner("account-1", "Account One"))
        store.openCrewNew()
        store.onLeaderNameChange("Leader")
        store.onFollowerNameChange("Follower")
        store.onLeaderCodeChange("abcd-2345")
        store.findLeaderCode()
        advanceUntilIdle()
        store.linkLeaderCode()
        assertTrue((store.state.value.dialog as ParticipantsDialog.CrewNew).form.leader.linkRequested)
        assertFalse(repo.calls.any { it.startsWith("linkMemberByCode") })
        store.confirmCrewNew()
        advanceUntilIdle()

        val leaderId = repo.savedParticipants.single().members.first().id
        assertTrue(repo.calls.contains("linkMemberByCode:p-new:$leaderId:abcd-2345"))
    }

    @Test
    fun sameUidCannotBeSelectedTwiceEvenWithDifferentCodes() = runTest(UnconfinedTestDispatcher()) {
        val store = prepare()
        val account = InviteCodeOwner("same", "Account")
        profiles.codes = mapOf("ABCD2345" to account, "EFGH2345" to account)
        store.openCrewNew()
        store.onLeaderCodeChange("ABCD-2345")
        store.onFollowerCodeChange("EFGH-2345")
        store.findLeaderCode()
        store.findFollowerCode()
        advanceUntilIdle()
        store.linkLeaderCode()
        store.linkFollowerCode()
        advanceUntilIdle()
        val form = (store.state.value.dialog as ParticipantsDialog.CrewNew).form
        assertTrue(form.leader.linkRequested)
        assertTrue(form.follower!!.alreadyLinked)
        assertFalse(form.follower.linkRequested)
        assertEquals("", form.follower.name)
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun arbiterIsFlaggedAsSoonAsTheCodeIsFound() = runTest(UnconfinedTestDispatcher()) {
        val store = prepare()
        repo.race.value = Response.Success(race.copy(arbiters = listOf("judge")))
        profiles.codes = mapOf("ABCD2345" to InviteCodeOwner("judge", "Judge"))
        store.openCrewNew()
        store.onLeaderCodeChange("ABCD-2345")
        store.findLeaderCode()
        advanceUntilIdle()

        val leader = (store.state.value.dialog as ParticipantsDialog.CrewNew).form.leader
        assertTrue(leader.found?.isArbiter == true)
        assertEquals(
            "Это арбитр. Он не может быть участником",
            Strings.consoleError(AppError.RaceRoleConflict(AppError.RaceRoleConflict.Role.ARBITER).toConsoleError()),
        )
        assertFalse(leader.canLink)
        assertEquals("Не удалось выполнить: Ошибка записи", Strings.consoleError(ConsoleError.Other("Ошибка записи")))
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun duplicateOnEditedCrewIsBlockedAtLookupAndSaveRechecksOtherCrews() = runTest(UnconfinedTestDispatcher()) {
        val participant = crew("current", 1)
        val store = prepare(listOf(participant))
        profiles.codes = mapOf("ABCD2345" to InviteCodeOwner("same", "Account"))
        store.openCrewAccounts(participant.toRow())
        advanceUntilIdle()
        store.onEditLeaderCodeChange("ABCD-2345")
        store.findEditLeaderCode()
        advanceUntilIdle()
        store.linkEditLeaderCode()
        store.onEditFollowerCodeChange("ABCD-2345")
        store.findEditFollowerCode()
        advanceUntilIdle()
        val preview = (store.state.value.dialog as ParticipantsDialog.CrewAccounts).form
        assertFalse(preview.follower!!.canLink)
        assertTrue(preview.follower.alreadyLinked)
        val other = crew("other", 2)
        repo.participants.value = Response.Success(listOf(participant,
            other.copy(members = listOf(other.members.first().copy(uid = "same"), other.members.last()))))
        advanceUntilIdle()
        store.confirmCrewAccounts()
        advanceUntilIdle()
        assertEquals(ConsoleError.Other(Strings.accountAlreadyLinkedToRace), store.state.value.error)
        assertTrue(repo.savedParticipants.isEmpty())
    }

    @Test
    fun accountLinkFillsOnlyBlankNamesForEveryNewCrewRole() = runTest(UnconfinedTestDispatcher()) {
        val store = prepare()
        profiles.codes = mapOf(
            "ABCD2345" to InviteCodeOwner("uid-leader", "Leader Account"),
            "EFGH2345" to InviteCodeOwner("uid-follower", "Follower Account"),
            "JKMN2345" to InviteCodeOwner("uid-second", "Second Account"),
        )
        store.openCrewNew()
        store.onLeaderNameChange("Typed name")
        store.toggleSecondFollower()
        store.onLeaderCodeChange("ABCD-2345")
        store.onFollowerCodeChange("EFGH-2345")
        store.onSecondFollowerCodeChange("JKMN-2345")
        store.findLeaderCode()
        store.findFollowerCode()
        store.findSecondFollowerCode()
        advanceUntilIdle()

        val preview = (store.state.value.dialog as ParticipantsDialog.CrewNew).form
        assertEquals("", preview.follower?.name)
        assertEquals("", preview.secondFollower?.name)
        store.linkLeaderCode()
        store.linkFollowerCode()
        store.linkSecondFollowerCode()
        advanceUntilIdle()

        val form = (store.state.value.dialog as ParticipantsDialog.CrewNew).form
        assertEquals("Typed name", form.leader.name)
        assertEquals("Follower Account", form.follower?.name)
        assertEquals("Second Account", form.secondFollower?.name)
    }

    @Test
    fun accountLinkFillsOnlyBlankNamesForEveryEditedCrewRole() = runTest(UnconfinedTestDispatcher()) {
        val participant = Participant(
            id = "p-empty",
            raceNumber = 9,
            members = listOf(
                CrewMember(id = "m-leader", role = MemberRole.LEADER, name = "Typed leader", sex = Sex.M),
                CrewMember(id = "m-follower", role = MemberRole.FOLLOWER, name = "", sex = Sex.F),
                CrewMember(id = "m-second", role = MemberRole.FOLLOWER, name = "", sex = Sex.M),
            ),
        )
        val store = prepare(listOf(participant))
        repo.participantContact.value = Response.Success(null)
        profiles.codes = mapOf(
            "ABCD2345" to InviteCodeOwner("uid-leader", "Leader Account"),
            "EFGH2345" to InviteCodeOwner("uid-follower", "Follower Account"),
            "JKMN2345" to InviteCodeOwner("uid-second", "Second Account"),
        )
        store.openCrewAccounts(participant.toRow())
        advanceUntilIdle()
        store.onEditLeaderCodeChange("ABCD-2345")
        store.onEditFollowerCodeChange("EFGH-2345")
        store.onEditSecondFollowerCodeChange("JKMN-2345")
        store.findEditLeaderCode()
        store.findEditFollowerCode()
        store.findEditSecondFollowerCode()
        advanceUntilIdle()

        val preview = (store.state.value.dialog as ParticipantsDialog.CrewAccounts).form
        assertEquals("", preview.follower?.name)
        assertEquals("", preview.secondFollower?.name)
        store.linkEditLeaderCode()
        store.linkEditFollowerCode()
        store.linkEditSecondFollowerCode()
        advanceUntilIdle()

        val form = (store.state.value.dialog as ParticipantsDialog.CrewAccounts).form
        assertEquals("Typed leader", form.leader.name)
        assertEquals("Follower Account", form.follower?.name)
        assertEquals("Second Account", form.secondFollower?.name)
    }

    @Test
    fun switchingToPaperDuringLookupIgnoresLateAccountResult() = runTest(UnconfinedTestDispatcher()) {
        val store = prepare()
        val lookupGate = CompletableDeferred<Unit>()
        profiles.lookupGate = lookupGate
        profiles.codes = mapOf("ABCD2345" to InviteCodeOwner("uid-1", "Account Name"))
        store.openCrewNew()
        store.onLeaderCodeChange("ABCD-2345")
        store.findLeaderCode()
        store.onLeaderNameChange("Name typed while lookup runs")
        store.onCrewChronicleModeChange(ChronicleMode.PAPER)
        lookupGate.complete(Unit)
        advanceUntilIdle()

        val form = (store.state.value.dialog as ParticipantsDialog.CrewNew).form
        assertEquals(ChronicleMode.PAPER, form.chronicleMode)
        assertFalse(form.leader.searching)
        assertNull(form.leader.found)
        assertEquals("", form.leader.code)
        assertEquals("Name typed while lookup runs", form.leader.name)
    }

    @Test
    fun editCrewLinkIsDeferredUntilSaveAndReportsLinkFailures() = runTest(UnconfinedTestDispatcher()) {
        val participant = crew("p1", 1)
        val store = prepare(listOf(participant))
        repo.participantContact.value = Response.Success(null)
        profiles.codes = mapOf("ABCD2345" to InviteCodeOwner("account-1", "Account One"))
        store.openCrewAccounts(participant.toRow())
        advanceUntilIdle()

        store.onEditFollowerCodeChange("abcd-2345")
        store.findEditFollowerCode()
        advanceUntilIdle()
        store.linkEditFollowerCode()
        assertFalse(repo.calls.any { it.startsWith("linkMemberByCode") })
        store.confirmCrewAccounts()
        advanceUntilIdle()

        assertTrue(repo.calls.contains("linkMemberByCode:p1:p1-follower:abcd-2345"))
        assertNull(store.state.value.dialog)

        val failureStore = prepare(listOf(participant))
        repo.participantContact.value = Response.Success(null)
        profiles.codes = mapOf("ABCD2345" to InviteCodeOwner("account-1", "Account One"))
        failureStore.openCrewAccounts(participant.toRow())
        advanceUntilIdle()
        failureStore.onEditFollowerCodeChange("abcd-2345")
        failureStore.findEditFollowerCode()
        advanceUntilIdle()
        failureStore.linkEditFollowerCode()
        repo.linkResult = Response.Failure(AppError.NetworkError("Missing or insufficient permissions."))
        assertFalse(repo.calls.any { it.startsWith("linkMemberByCode") })
        failureStore.confirmCrewAccounts()
        advanceUntilIdle()

        val form = (failureStore.state.value.dialog as ParticipantsDialog.CrewAccounts).form
        val follower = requireNotNull(form.follower)
        assertEquals(ConsoleError.PermissionDenied, failureStore.state.value.error)
        assertFalse(follower.linking)
        assertTrue(follower.linkRequested)
        assertEquals("abcd-2345", follower.code)
    }

    @Test
    fun freshStoreReadsAccountSnapshotWithoutOverwritingRaceNameOrUsingInviteCode() = runTest(UnconfinedTestDispatcher()) {
        val participant = triple()
        val store = prepare(listOf(participant))
        repo.participantContact.value = Response.Success(ParticipantContact(
            phone = "+12345678901",
            accountNames = mapOf("uid-leader" to "Alexey Krichun", "uid-follower-2" to "Another Name"),
        ))
        store.openCrewAccounts(participant.toRow())
        advanceUntilIdle()
        fun form() = (store.state.value.dialog as ParticipantsDialog.CrewAccounts).form
        assertEquals("Leader", form().leader.name)
        assertEquals("Alexey Krichun", form().leader.accountName)
        assertNull(form().follower?.accountName) // Legacy link has no name snapshot.
        assertEquals("Another Name", form().secondFollower?.accountName)
        assertEquals("+12345678901", form().phone)
        store.onEditLeaderNameChange("Коля")
        assertEquals("Коля", form().leader.name)
        assertEquals("Alexey Krichun", form().leader.accountName)
        assertTrue(profiles.lookups.isEmpty())
    }

    @Test
    fun editUnlinkIsDeferredUntilSave() = runTest(UnconfinedTestDispatcher()) {
        val participant = Participant(
            id = "p-linked",
            raceNumber = 2,
            members = listOf(
                CrewMember(id = "lead-id", role = MemberRole.LEADER, name = "Leader", sex = Sex.M),
                CrewMember(id = "follow-id", role = MemberRole.FOLLOWER, name = "Follower", sex = Sex.F, uid = "account-1"),
            ),
        )
        val store = prepare(listOf(participant))
        repo.participantContact.value = Response.Success(null)
        store.openCrewAccounts(participant.toRow())
        advanceUntilIdle()

        store.unlinkEditFollower()
        assertFalse(repo.calls.any { it.startsWith("unlinkMember") })
        val pending = (store.state.value.dialog as ParticipantsDialog.CrewAccounts).form
        assertTrue(pending.follower?.unlinkRequested == true)
        store.confirmCrewAccounts()
        advanceUntilIdle()

        assertTrue(repo.calls.contains("unlinkMember:p-linked:follow-id"))
        assertNull(store.state.value.dialog)
    }

    @Test
    fun cleanDialogClosesAndDirtyDialogAsksBeforeDiscarding() = runTest(UnconfinedTestDispatcher()) {
        val store = prepare()
        store.openCrewNew()
        store.closeDialog()
        assertNull(store.state.value.dialog)

        store.openCrewNew()
        store.onLeaderNameChange("Leader")
        store.closeDialog()
        assertIs<ParticipantsDialog.ConfirmDiscard>(store.state.value.dialog)
        store.keepEditing()
        assertIs<ParticipantsDialog.CrewNew>(store.state.value.dialog)
        store.closeDialog()
        store.discardChanges()
        assertNull(store.state.value.dialog)

        store.openCrewNew()
        store.onLeaderNameChange("Leader")
        store.onFollowerNameChange("Follower")
        store.closeDialog()
        store.savePendingChanges()
        advanceUntilIdle()
        assertNull(store.state.value.dialog)
        assertEquals(2, repo.savedParticipants.single().members.size)
    }

    @Test
    fun internationalPhoneValidationAcceptsMultipleCountryCodesAndRejectsInvalidValues() {
        assertNull(validateInternationalPhone("+1 202-555-0100"))
        assertNull(validateInternationalPhone("+49 (30) 12345678"))
        assertNull(validateInternationalPhone("+7 921 555 12 34"))
        assertNull(validateInternationalPhone(""))
        assertEquals(org.gmautostop.hitchlogmp.console.Strings.invalidPhone, validateInternationalPhone("8 921 555 12 34"))
        assertEquals(org.gmautostop.hitchlogmp.console.Strings.invalidPhone, validateInternationalPhone("+1 123"))
    }

    @Test
    fun contactReadFailureBlocksEditSaveInsteadOfOverwritingPhone() = runTest(UnconfinedTestDispatcher()) {
        val participant = crew("p1", 1)
        val store = prepare(listOf(participant))
        repo.participantContact.value = Response.Failure(AppError.NetworkError("Missing or insufficient permissions."))
        store.openCrewAccounts(participant.toRow())
        advanceUntilIdle()

        val form = (store.state.value.dialog as ParticipantsDialog.CrewAccounts).form
        assertFalse(form.contactLoaded)
        assertFalse(form.canSave)
        assertEquals(ConsoleError.PermissionDenied, store.state.value.error)
        store.confirmCrewAccounts()
        assertTrue(repo.savedParticipants.isEmpty())
        assertTrue(repo.savedContacts.isEmpty())
    }

    @Test
    fun editLoadsContactBeforeSaveAndPreservesEveryTripleMemberId() = runTest(UnconfinedTestDispatcher()) {
        val participant = triple()
        val store = prepare(listOf(participant))
        repo.participantContact.value = Response.Success(ParticipantContact("+7 900 000-00-00"))
        store.openCrewAccounts(participant.toRow())
        advanceUntilIdle()

        var form = (store.state.value.dialog as ParticipantsDialog.CrewAccounts).form
        assertTrue(form.contactLoaded)
        assertEquals("+7 900 000-00-00", form.phone)
        store.onEditSecondFollowerNameChange("Renamed follower")
        store.confirmCrewAccounts()
        advanceUntilIdle()

        val saved = repo.savedParticipants.single()
        assertEquals(participant.members.map { it.id }, saved.members.map { it.id })
        assertEquals(participant.members.map { it.uid }, saved.members.map { it.uid })
        assertEquals("Renamed follower", saved.members.last().name)
        assertEquals(ParticipantContact("+7 900 000-00-00"), repo.savedContacts.single())
    }

    private fun crew(id: String, number: Int) = Participant(
        id = id,
        raceNumber = number,
        members = listOf(
            CrewMember(id = "$id-leader", role = MemberRole.LEADER, name = "Leader", sex = Sex.M),
            CrewMember(id = "$id-follower", role = MemberRole.FOLLOWER, name = "Follower", sex = Sex.F),
        ),
        chronicleMode = ChronicleMode.APP,
    )

    private fun triple() = Participant(
        id = "p-triple",
        raceNumber = 3,
        members = listOf(
            CrewMember(id = "leader-id", role = MemberRole.LEADER, name = "Leader", sex = Sex.M, uid = "uid-leader"),
            CrewMember(id = "follower-id-1", role = MemberRole.FOLLOWER, name = "Follower 1", sex = Sex.F, uid = "uid-follower-1"),
            CrewMember(id = "follower-id-2", role = MemberRole.FOLLOWER, name = "Follower 2", sex = Sex.M, uid = "uid-follower-2"),
        ),
        chronicleMode = ChronicleMode.APP,
    )
}
