package org.gmautostop.hitchlogmp.console.participants

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.console.races.ConsoleError
import org.gmautostop.hitchlogmp.console.races.awaitResult
import org.gmautostop.hitchlogmp.console.races.toConsoleError
import org.gmautostop.hitchlogmp.console.races.formatShortTime
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.logic.withMemberIds
import org.gmautostop.hitchlogmp.domain.model.race.ChronicleMode
import org.gmautostop.hitchlogmp.domain.model.race.CrewMember
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.ParticipantContact
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.Sex
import org.gmautostop.hitchlogmp.domain.repository.ProfileRepository
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Participants screen state store. One store per open screen: [scope] is the screen's
 * and is cancelled when the screen closes.
 */
class ParticipantsStore(
    private val raceId: String,
    private val uid: String,
    private val raceRepository: RaceRepository,
    private val profileRepository: ProfileRepository,
    private val scope: CoroutineScope,
    private val navigate: (org.gmautostop.hitchlogmp.console.routing.ConsoleRoute) -> Unit,
    now: Flow<Instant> = minuteTicker(),
) {
    private val ui = MutableStateFlow(ParticipantsState())

    /** Latest race as read, for writes that take the whole race. */
    private var race: org.gmautostop.hitchlogmp.domain.model.race.Race? = null

    /** Latest participants list for checking already-linked accounts. */
    private var participants: List<org.gmautostop.hitchlogmp.domain.model.race.Participant> = emptyList()

    /** Exposes the race flow for the screen's navigation header. */
    val raceFlow: Flow<Response<org.gmautostop.hitchlogmp.domain.model.race.Race>> = raceRepository.observeRace(raceId)

    /** Whether any write operation is in progress. */
    val isBusy: Boolean get() = ui.value.busy

    private var crewsWithChronicles = emptySet<String>()

    private fun accountRemovalLocked(participantId: String, time: Instant = Clock.System.now()): Boolean =
        race?.startAt?.let { it <= time && participantId in crewsWithChronicles } == true

    val state: StateFlow<ParticipantsState> = combine(
        raceRepository.observeRace(raceId).onEach { (it as? Response.Success)?.let { r -> race = r.data } },
        raceRepository.observeParticipants(raceId).onStart { emit(Response.Loading()) }.onEach { (it as? Response.Success)?.let { p -> participants = p.data } },
        raceRepository.observePublicParticipants(raceId).onStart { emit(Response.Loading()) },
        combine(now, raceRepository.observeRaceLogs(raceId).onStart { emit(Response.Loading()) }) { time, logs ->
            if (logs is Response.Success) {
                crewsWithChronicles = logs.data.mapNotNull { it.participantId }.toSet()
            }
            time
        },
        ui,
    ) { raceResponse, participantsResponse, publicParticipantsResponse, time, uiState ->
        val content = when (raceResponse) {
            is Response.Loading -> ParticipantsContent.Loading
            is Response.Failure -> ParticipantsContent.Error(raceResponse.error.toConsoleError())
            is Response.Success -> computeParticipantsContent(
                raceResponse.data,
                participantsResponse,
                publicParticipantsResponse,
            )
        }
        val dialog = uiState.dialog
        uiState.copy(
            content = content,
            dialog = if (dialog is ParticipantsDialog.CrewAccounts) {
                dialog.copy(form = dialog.form.copy(accountRemovalLocked = accountRemovalLocked(dialog.form.participantId, time)))
            } else dialog,
        )
    }.stateIn(scope, SharingStarted.Eagerly, ParticipantsState())

    fun dismissError() = ui.update { it.copy(error = null) }

    fun closeDialog() {
        val current = ui.value
        val busyDialog = current.busy ||
            (current.dialog as? ParticipantsDialog.CrewNew)?.form?.saving == true ||
            (current.dialog as? ParticipantsDialog.CrewAccounts)?.form?.saving == true ||
            (current.dialog as? ParticipantsDialog.Publish)?.data?.publishing == true
        if (busyDialog) return
        val dirty = when (val dialog = current.dialog) {
            is ParticipantsDialog.CrewNew -> dialog.form.dirty
            is ParticipantsDialog.CrewAccounts -> dialog.form.dirty
            else -> false
        }
        ui.update { state ->
            val dialog = state.dialog ?: return@update state
            if (dirty) state.copy(dialog = ParticipantsDialog.ConfirmDiscard(dialog)) else state.copy(dialog = null)
        }
    }

    fun keepEditing() = ui.update { state ->
        val discard = state.dialog as? ParticipantsDialog.ConfirmDiscard ?: return@update state
        state.copy(dialog = discard.pending)
    }

    fun savePendingChanges() {
        val discard = ui.value.dialog as? ParticipantsDialog.ConfirmDiscard ?: return
        ui.update { it.copy(dialog = discard.pending) }
        when (discard.pending) {
            is ParticipantsDialog.CrewNew -> confirmCrewNew()
            is ParticipantsDialog.CrewAccounts -> confirmCrewAccounts()
            else -> Unit
        }
    }

    fun discardChanges() = ui.update { state ->
        if (state.dialog is ParticipantsDialog.ConfirmDiscard) state.copy(dialog = null, error = null) else state
    }

    // =========== CrewNew dialog ===========

    fun openCrewNew() {
        val nextNumber = (state.value.content as? ParticipantsContent.Loaded)?.rows?.maxByOrNull { it.number ?: 0 }?.number?.plus(1) ?: 1
        ui.update { it.copy(error = null, dialog = ParticipantsDialog.CrewNew(CrewNewForm(number = nextNumber.toString()))) }
    }

    fun onCrewNumberChange(value: String) = editCrewNew { it.copy(number = value, numberError = validateNumber(value)) }

    private fun validateNumber(value: String, participantId: String? = null): String? {
        return validateCrewNumber(value, participants, participantId)
    }

    fun onCrewPhoneChange(value: String) = editCrewNew { it.copy(phone = value, phoneError = validateInternationalPhone(value)) }

    fun onCrewChronicleModeChange(mode: ChronicleMode) = editCrewNew { form ->
        if (mode == ChronicleMode.PAPER) form.copy(
            chronicleMode = mode,
            leader = form.leader.clearAccountSelection(),
            follower = form.follower?.clearAccountSelection(),
            secondFollower = form.secondFollower?.clearAccountSelection(),
        ) else form.copy(chronicleMode = mode)
    }

    fun onLeaderNameChange(value: String) = editCrewNew { form ->
        form.copy(
            leader = form.leader.copy(name = value),
            leaderNameError = if (value.trim().isEmpty()) Strings.enterName else null
        )
    }

    fun onLeaderSexChange(sex: Sex) = editCrewNew { form ->
        form.copy(leader = form.leader.copy(sex = sex))
    }

    fun onLeaderCodeChange(value: String) = editCrewNew { form ->
        if (form.leader.searching) form else form.copy(leader = form.leader.copy(code = value, alreadyLinked = false, notFound = false, found = null, linking = false, linkRequested = false))
    }

    fun findLeaderCode() {
        val form = crewNewForm() ?: return
        if (form.leader.searching) return
        val normalized = form.leaderCodeNormalized ?: return
        editCrewNew { it.copy(leader = it.leader.copy(searching = true, notFound = false, found = null)) }
        scope.launch {
            val result = profileRepository.findUserByCode(normalized).awaitResult()
            ui.update { it.copy(error = (result as? Response.Failure)?.error?.toConsoleError()) }
            editCrewNew { current ->
                if (result is Response.Success) {
                    val owner = result.data
                    val alreadyLinked = owner != null && !accountsAvailable(current.selectedAccounts() + owner.uid)
                    if (current.chronicleMode == ChronicleMode.PAPER || current.leader.codeNormalized != normalized) {
                        current.copy(leader = current.leader.copy(searching = false))
                    } else current.copy(leader = current.leader.copy(
                        searching = false,
                        found = owner?.let { FoundAccount(it.uid, it.displayName, "Email", isArbiter = race?.isArbiter(it.uid) == true) },
                        notFound = owner == null,
                        alreadyLinked = alreadyLinked,
                        linking = false,
                    ))
                } else {
                    current.copy(leader = current.leader.copy(searching = false))
                }
            }
        }
    }

    // The repository cannot see other links queued in this unsaved dialog.
    private fun accountsAvailable(accounts: List<String>, editingId: String? = null): Boolean =
        accounts.distinct().size == accounts.size && participants.none { crew ->
            crew.id != editingId && crew.members.any { it.uid in accounts }
        }

    private fun hasArbiterConflict(accounts: List<String>): Boolean {
        val arbiters = race?.arbiters.orEmpty()
        if (accounts.none { it in arbiters }) return false
        ui.update { it.copy(error = ConsoleError.AlreadyArbiter) }
        return true
    }

    private fun CrewNewForm.selectedAccounts(): List<String> =
        listOfNotNull(leader, follower, secondFollower).mapNotNull { member ->
            if (member.linkRequested) member.found?.uid else null
        }

    fun linkLeaderCode() {
        val form = crewNewForm() ?: return
        val member = form.leader
        val account = member.found ?: return
        if (!member.canLink || form.chronicleMode == ChronicleMode.PAPER) return
        if (hasArbiterConflict(listOf(account.uid))) return
        if (!accountsAvailable(form.selectedAccounts() + account.uid)) {
            editCrewNew { it.copy(leader = member.copy(found = null, alreadyLinked = true)) }
            return
        }
        val selected = member.copy(linkRequested = true, name = member.name.ifBlank { account.displayName })
        editCrewNew { it.copy(leader = selected, leaderNameError = if (selected.name.isBlank()) Strings.enterName else null) }
    }

    fun unlinkLeaderCode() = editCrewNew { it.copy(leader = it.leader.clearAccountSelection()) }

    fun linkFollowerCode() {
        val form = crewNewForm() ?: return
        val member = form.follower ?: return
        val account = member.found ?: return
        if (!member.canLink || form.chronicleMode == ChronicleMode.PAPER) return
        if (hasArbiterConflict(listOf(account.uid))) return
        if (!accountsAvailable(form.selectedAccounts() + account.uid)) {
            editCrewNew { it.copy(follower = member.copy(found = null, alreadyLinked = true)) }
            return
        }
        val selected = member.copy(linkRequested = true, name = member.name.ifBlank { account.displayName })
        editCrewNew { it.copy(follower = selected, followerNameError = if (selected.name.isBlank()) Strings.enterName else null) }
    }

    fun unlinkFollowerCode() = editCrewNew { it.copy(follower = it.follower?.clearAccountSelection()) }

    fun onFollowerNameChange(value: String) = editCrewNew { form ->
        form.follower?.let { follower ->
            form.copy(
                follower = follower.copy(name = value),
                followerNameError = if (value.trim().isEmpty()) Strings.enterName else null
            )
        } ?: form
    }

    fun onFollowerSexChange(sex: Sex) = editCrewNew { form ->
        form.follower?.let { follower ->
            form.copy(follower = follower.copy(sex = sex))
        } ?: form
    }

    fun onFollowerCodeChange(value: String) = editCrewNew { form ->
        form.follower?.let { follower ->
            if (follower.searching) form else form.copy(follower = follower.copy(code = value, alreadyLinked = false, notFound = false, found = null, linking = false, linkRequested = false))
        } ?: form
    }

    fun findFollowerCode() {
        val form = crewNewForm() ?: return
        val follower = form.follower ?: return
        if (follower.searching) return
        val normalized = form.followerCodeNormalized ?: return
        editCrewNew { it.copy(follower = it.follower?.copy(searching = true, notFound = false, found = null)) }
        scope.launch {
            val result = profileRepository.findUserByCode(normalized).awaitResult()
            ui.update { it.copy(error = (result as? Response.Failure)?.error?.toConsoleError()) }
            editCrewNew { current ->
                if (result is Response.Success) {
                    val owner = result.data
                    val alreadyLinked = owner != null && !accountsAvailable(current.selectedAccounts() + owner.uid)
                    val currentFollower = current.follower
                    if (current.chronicleMode == ChronicleMode.PAPER || currentFollower?.codeNormalized != normalized) {
                        current.copy(follower = currentFollower?.copy(searching = false))
                    } else current.copy(follower = currentFollower.copy(
                        searching = false,
                        found = owner?.let { FoundAccount(it.uid, it.displayName, "Email", isArbiter = race?.isArbiter(it.uid) == true) },
                        notFound = owner == null,
                        alreadyLinked = alreadyLinked,
                        linking = false,
                    ))
                } else {
                    current.copy(follower = current.follower?.copy(searching = false))
                }
            }
        }
    }

    fun toggleFollower() = editCrewNew { form ->
        if (form.hasFollower) form.copy(follower = null) else form.copy(follower = CrewMemberForm(role = MemberRole.FOLLOWER))
    }

    fun toggleSecondFollower() = editCrewNew { form ->
        if (form.hasSecondFollower) form.copy(secondFollower = null) else form.copy(secondFollower = CrewMemberForm(role = MemberRole.FOLLOWER))
    }

    fun onSecondFollowerNameChange(value: String) = editCrewNew { form -> form.copy(secondFollower = form.secondFollower?.copy(name = value), secondFollowerNameError = if (value.trim().isEmpty()) Strings.enterName else null) }
    fun onSecondFollowerSexChange(sex: Sex) = editCrewNew { form -> form.copy(secondFollower = form.secondFollower?.copy(sex = sex)) }
    fun onSecondFollowerCodeChange(value: String) = editCrewNew { form -> form.copy(secondFollower = form.secondFollower?.copy(code = value, alreadyLinked = false, notFound = false, found = null, linking = false, linkRequested = false)) }
    fun findSecondFollowerCode() {
        val member = crewNewForm()?.secondFollower ?: return
        if (member.searching) return
        val normalized = InviteCode.normalize(member.code) ?: return
        editCrewNew { it.copy(secondFollower = it.secondFollower?.copy(searching = true, notFound = false, found = null)) }
        scope.launch {
            val result = profileRepository.findUserByCode(normalized).awaitResult()
            ui.update { it.copy(error = (result as? Response.Failure)?.error?.toConsoleError()) }
            editCrewNew { form ->
                val owner = (result as? Response.Success)?.data
                val linked = owner != null && !accountsAvailable(form.selectedAccounts() + owner.uid)
                val member = form.secondFollower
                if (form.chronicleMode == ChronicleMode.PAPER || member?.codeNormalized != normalized) {
                    form.copy(secondFollower = member?.copy(searching = false))
                } else form.copy(
                    secondFollower = member.copy(searching = false, linking = false, found = owner?.let { FoundAccount(it.uid, it.displayName, "Email", isArbiter = race?.isArbiter(it.uid) == true) }, notFound = result is Response.Success && owner == null, alreadyLinked = linked),
                )
            }
        }
    }
    fun linkSecondFollowerCode() {
        val form = crewNewForm() ?: return
        val member = form.secondFollower ?: return
        val account = member.found ?: return
        if (!member.canLink || form.chronicleMode == ChronicleMode.PAPER) return
        if (hasArbiterConflict(listOf(account.uid))) return
        if (!accountsAvailable(form.selectedAccounts() + account.uid)) {
            editCrewNew { it.copy(secondFollower = member.copy(found = null, alreadyLinked = true)) }
            return
        }
        val selected = member.copy(linkRequested = true, name = member.name.ifBlank { account.displayName })
        editCrewNew { it.copy(secondFollower = selected, secondFollowerNameError = if (selected.name.isBlank()) Strings.enterName else null) }
    }

    fun unlinkSecondFollowerCode() = editCrewNew { it.copy(secondFollower = it.secondFollower?.clearAccountSelection()) }

    @OptIn(ExperimentalUuidApi::class)
    fun confirmCrewNew() {
        val form = crewNewForm() ?: return
        if (!form.canSave) return
        if (hasArbiterConflict(form.selectedAccounts())) return
        if (!accountsAvailable(form.selectedAccounts())) {
            ui.update { it.copy(error = ConsoleError.Other(Strings.accountAlreadyLinkedToRace)) }
            return
        }
        dismissError()
        editCrewNew { it.copy(saving = true) }
        scope.launch {
            val number = form.number.trim().toIntOrNull() ?: return@launch
            val members = buildList<CrewMember> {
                add(form.leader.toCrewMember())
                form.follower?.let { add(it.toCrewMember()) }
                form.secondFollower?.let { add(it.toCrewMember()) }
            }
            val participant = Participant(
                raceNumber = number,
                members = members,
                chronicleMode = form.chronicleMode,
            ).withMemberIds { Uuid.random().toString() }
            val saveResult = raceRepository.saveParticipant(raceId, participant).awaitResult()
            if (saveResult is Response.Failure) {
                editCrewNew { it.copy(saving = false, numberError = when (saveResult.error) {
                    AppError.AlreadyExists -> Strings.crewNumberTaken
                    else -> null
                }) }
                if (saveResult.error != AppError.AlreadyExists) ui.update { it.copy(error = saveResult.error.toConsoleError()) }
                return@launch
            }
            val participantId = (saveResult as Response.Success<String>).data
            // Link accounts if codes were provided
            if (form.leader.linkRequested && form.leaderCodeNormalized != null) {
                val leaderMemberId = participant.members.first { it.role == MemberRole.LEADER }.id
                val link = raceRepository.linkMemberByCode(raceId, participantId, leaderMemberId, form.leader.code).awaitResult()
                if (link is Response.Failure) { ui.update { it.copy(dialog = null, error = link.error.toParticipantLinkError()) }; return@launch }
            }
            if (form.follower?.linkRequested == true && form.followerCodeNormalized != null) {
                val followerMemberId = participant.members.firstOrNull { it.role == MemberRole.FOLLOWER }?.id
                followerMemberId?.let {
                    val link = raceRepository.linkMemberByCode(raceId, participantId, it, form.follower!!.code).awaitResult()
                    if (link is Response.Failure) { ui.update { state -> state.copy(dialog = null, error = link.error.toParticipantLinkError()) }; return@launch }
                }
            }
            form.secondFollower?.takeIf { it.linkRequested && InviteCode.normalize(it.code) != null }?.let { memberForm ->
                val memberId = participant.members.last { it.role == MemberRole.FOLLOWER }.id
                val link = raceRepository.linkMemberByCode(raceId, participantId, memberId, memberForm.code).awaitResult()
                if (link is Response.Failure) { ui.update { it.copy(dialog = null, error = link.error.toParticipantLinkError()) }; return@launch }
            }
            // Save contact if provided
            if (form.phone.trim().isNotEmpty()) {
                val contact = raceRepository.saveParticipantContact(raceId, participantId, ParticipantContact(form.phone.trim())).awaitResult()
                if (contact is Response.Failure) { ui.update { it.copy(dialog = null, error = contact.error.toConsoleError()) }; return@launch }
            }
            ui.update { it.copy(dialog = null, error = null) }
        }
    }

    private fun CrewMemberForm.toCrewMember(): CrewMember = CrewMember(
        role = role,
        name = name.trim(),
        sex = sex,
        uid = null, // links are done after save
        id = "",
    )

    private fun crewNewForm(): CrewNewForm? = (ui.value.dialog as? ParticipantsDialog.CrewNew)?.form

    private fun editCrewNew(change: (CrewNewForm) -> CrewNewForm) = ui.update { state ->
        val dialog = state.dialog as? ParticipantsDialog.CrewNew ?: return@update state
        state.copy(dialog = ParticipantsDialog.CrewNew(change(dialog.form).copy(dirty = true)))
    }

    // =========== CrewAccounts dialog (edit existing) ===========

    fun openCrewAccounts(row: ParticipantRow) {
        // Get the full participant from the cached participants list
        val participant = participants.firstOrNull { it.id == row.id } ?: return
        // Phone is loaded asynchronously; start with empty and update if needed
        val members = participant.members.toList()
        val form = CrewAccountsForm(
            participantId = participant.id,
            number = participant.raceNumber?.toString() ?: "",
            phone = "",
            chronicleMode = participant.chronicleMode,
            leader = members.first { it.role == MemberRole.LEADER }.toEditForm(),
            follower = members.firstOrNull { it.role == MemberRole.FOLLOWER }?.toEditForm(),
            secondFollower = members.filter { it.role == MemberRole.FOLLOWER }.getOrNull(1)?.toEditForm(),
        )
        ui.update { it.copy(error = null, dialog = ParticipantsDialog.CrewAccounts(form)) }
        // Load contact asynchronously and update form if found
        scope.launch {
            val result = raceRepository.observeParticipantContact(raceId, participant.id).awaitResult()
            when (result) {
                is Response.Success -> ui.update { state ->
                    val dialog = state.dialog as? ParticipantsDialog.CrewAccounts ?: return@update state
                    if (dialog.form.participantId != participant.id) return@update state
                    val names = result.data?.accountNames.orEmpty()
                    fun CrewMemberEditForm.withAccountName() = copy(accountName = uid?.let(names::get))
                    val current = dialog.form
                    state.copy(dialog = ParticipantsDialog.CrewAccounts(current.copy(
                        phone = result.data?.phone.orEmpty(),
                        contactLoaded = true,
                        leader = current.leader.withAccountName(),
                        follower = current.follower?.withAccountName(),
                        secondFollower = current.secondFollower?.withAccountName(),
                    )))
                }
                is Response.Failure -> ui.update { it.copy(error = result.error.toConsoleError()) }
                is Response.Loading -> Unit
            }
        }
    }

    private fun CrewMember.toEditForm(): CrewMemberEditForm = CrewMemberEditForm(
        memberId = id,
        role = role,
        name = name.trim(),
        sex = sex,
        uid = uid,
        code = "",
        alreadyLinked = false,
    )

    fun onEditNumberChange(value: String) = editCrewAccounts { it.copy(number = value, numberError = validateNumber(value, it.participantId)) }

    fun onEditPhoneChange(value: String) = editCrewAccounts { it.copy(phone = value, phoneError = validateInternationalPhone(value)) }

    fun onEditChronicleModeChange(mode: ChronicleMode) = editCrewAccounts { form ->
        if (mode == ChronicleMode.PAPER) form.copy(
            chronicleMode = mode,
            leader = form.leader.clearLookupState(),
            follower = form.follower?.clearLookupState(),
            secondFollower = form.secondFollower?.clearLookupState(),
        ) else form.copy(chronicleMode = mode)
    }

    fun onEditLeaderNameChange(value: String) = editCrewAccounts { form ->
        form.copy(
            leader = form.leader.copy(name = value),
                leaderNameError = if (value.trim().isEmpty()) Strings.enterName else null
        )
    }

    fun onEditLeaderSexChange(sex: Sex) = editCrewAccounts { form ->
        form.copy(leader = form.leader.copy(sex = sex))
    }

    fun onEditLeaderCodeChange(value: String) = editCrewAccounts { form ->
        form.copy(leader = form.leader.copy(code = value, alreadyLinked = false, notFound = false, found = null, linkRequested = false))
    }

    fun findEditLeaderCode() {
        val form = crewAccountsForm() ?: return
        if (form.leader.searching || form.leader.linking) return
        val normalized = form.leader.codeNormalized ?: return
        editCrewAccounts { it.copy(leader = it.leader.copy(searching = true, notFound = false, found = null)) }
        scope.launch {
            val result = profileRepository.findUserByCode(normalized).awaitResult()
            ui.update { it.copy(error = (result as? Response.Failure)?.error?.toConsoleError()) }
            editCrewAccounts { current ->
                if (result is Response.Success) {
                    val owner = result.data
                    val alreadyLinked = owner != null && !accountsAvailable(current.selectedAccounts() + owner.uid, current.participantId)
                    if (current.chronicleMode == ChronicleMode.PAPER || current.leader.codeNormalized != normalized) {
                        current.copy(leader = current.leader.copy(searching = false))
                    } else current.copy(leader = current.leader.copy(
                        searching = false,
                        found = owner?.let { FoundAccount(it.uid, it.displayName, "Email", isArbiter = race?.isArbiter(it.uid) == true) },
                        notFound = owner == null,
                        alreadyLinked = alreadyLinked,
                    ))
                } else {
                    current.copy(leader = current.leader.copy(searching = false))
                }
            }
        }
    }

    private fun CrewAccountsForm.selectedAccounts(): List<String> =
        listOfNotNull(leader, follower, secondFollower).mapNotNull { member ->
            if (member.linkRequested) member.found?.uid else member.uid?.takeUnless { member.unlinkRequested }
        }

    fun linkEditLeaderCode() {
        val form = crewAccountsForm() ?: return
        val member = form.leader
        val account = member.found ?: return
        if (!member.canLink || form.chronicleMode == ChronicleMode.PAPER) return
        if (hasArbiterConflict(listOf(account.uid))) return
        if (!accountsAvailable(form.selectedAccounts() + account.uid, form.participantId)) {
            editCrewAccounts { it.copy(leader = member.copy(found = null, alreadyLinked = true)) }
            return
        }
        val selected = member.copy(linkRequested = true, name = member.name.ifBlank { account.displayName })
        editCrewAccounts { it.copy(leader = selected, leaderNameError = if (selected.name.isBlank()) Strings.enterName else null) }
    }

    fun cancelEditLeaderLink() = editCrewAccounts { it.copy(leader = it.leader.clearAccountSelection()) }

    fun unlinkEditLeader() {
        val form = crewAccountsForm() ?: return
        if (accountRemovalLocked(form.participantId)) return
        if (!form.leader.canUnlink) return
        editCrewAccounts { it.copy(leader = it.leader.copy(unlinkRequested = true, code = "", found = null, notFound = false)) }
    }

    fun cancelEditLeaderUnlink() = editCrewAccounts { it.copy(leader = it.leader.clearLookupState()) }

    fun onEditFollowerNameChange(value: String) = editCrewAccounts { form ->
        form.follower?.let { follower ->
            form.copy(
                follower = follower.copy(name = value),
                followerNameError = if (value.trim().isEmpty()) Strings.enterName else null
            )
        } ?: form
    }

    fun onEditFollowerSexChange(sex: Sex) = editCrewAccounts { form ->
        form.follower?.let { follower ->
            form.copy(follower = follower.copy(sex = sex))
        } ?: form
    }

    fun onEditFollowerCodeChange(value: String) = editCrewAccounts { form ->
        form.follower?.let { follower ->
            if (follower.searching || follower.linking) form else form.copy(follower = follower.copy(code = value, alreadyLinked = false, notFound = false, found = null, linkRequested = false))
        } ?: form
    }

    fun findEditFollowerCode() {
        val form = crewAccountsForm() ?: return
        val follower = form.follower ?: return
        if (follower.searching || follower.linking) return
        val normalized = follower.codeNormalized ?: return
        editCrewAccounts { it.copy(follower = it.follower?.copy(searching = true, notFound = false, found = null)) }
        scope.launch {
            val result = profileRepository.findUserByCode(normalized).awaitResult()
            ui.update { it.copy(error = (result as? Response.Failure)?.error?.toConsoleError()) }
            editCrewAccounts { current ->
                if (result is Response.Success) {
                    val owner = result.data
                    val alreadyLinked = owner != null && !accountsAvailable(current.selectedAccounts() + owner.uid, current.participantId)
                    val currentFollower = current.follower
                    if (current.chronicleMode == ChronicleMode.PAPER || currentFollower?.codeNormalized != normalized) {
                        current.copy(follower = currentFollower?.copy(searching = false))
                    } else current.copy(follower = currentFollower.copy(
                        searching = false,
                        found = owner?.let { FoundAccount(it.uid, it.displayName, "Email", isArbiter = race?.isArbiter(it.uid) == true) },
                        notFound = owner == null,
                        alreadyLinked = alreadyLinked,
                    ))
                } else {
                    current.copy(follower = current.follower?.copy(searching = false))
                }
            }
        }
    }

    fun linkEditFollowerCode() {
        val form = crewAccountsForm() ?: return
        val member = form.follower ?: return
        val account = member.found ?: return
        if (!member.canLink || form.chronicleMode == ChronicleMode.PAPER) return
        if (hasArbiterConflict(listOf(account.uid))) return
        if (!accountsAvailable(form.selectedAccounts() + account.uid, form.participantId)) {
            editCrewAccounts { it.copy(follower = member.copy(found = null, alreadyLinked = true)) }
            return
        }
        val selected = member.copy(linkRequested = true, name = member.name.ifBlank { account.displayName })
        editCrewAccounts { it.copy(follower = selected, followerNameError = if (selected.name.isBlank()) Strings.enterName else null) }
    }

    fun cancelEditFollowerLink() = editCrewAccounts { it.copy(follower = it.follower?.clearAccountSelection()) }

    fun unlinkEditFollower() {
        val form = crewAccountsForm() ?: return
        if (accountRemovalLocked(form.participantId)) return
        val follower = form.follower ?: return
        if (!follower.canUnlink) return
        editCrewAccounts { it.copy(follower = it.follower?.copy(unlinkRequested = true, code = "", found = null, notFound = false)) }
    }

    fun cancelEditFollowerUnlink() = editCrewAccounts { it.copy(follower = it.follower?.clearLookupState()) }

    fun toggleEditFollower() = editCrewAccounts { form ->
        if (form.follower?.uid != null && accountRemovalLocked(form.participantId)) return@editCrewAccounts form
        if (form.hasFollower) form.copy(follower = null) else form.copy(follower = CrewMemberEditForm(
            memberId = "",
            role = MemberRole.FOLLOWER,
            name = "",
            sex = Sex.F,
        ))
    }

    fun toggleEditSecondFollower() = editCrewAccounts { form ->
        if (form.secondFollower?.uid != null && accountRemovalLocked(form.participantId)) return@editCrewAccounts form
        if (form.hasSecondFollower) form.copy(secondFollower = null) else form.copy(secondFollower = CrewMemberEditForm(memberId = "", role = MemberRole.FOLLOWER, name = "", sex = Sex.F))
    }

    fun onEditSecondFollowerNameChange(value: String) = editCrewAccounts { f -> f.copy(secondFollower = f.secondFollower?.copy(name = value), secondFollowerNameError = if (value.trim().isEmpty()) Strings.enterName else null) }
    fun onEditSecondFollowerSexChange(sex: Sex) = editCrewAccounts { f -> f.copy(secondFollower = f.secondFollower?.copy(sex = sex)) }
    fun onEditSecondFollowerCodeChange(value: String) = editCrewAccounts { f -> f.copy(secondFollower = f.secondFollower?.copy(code = value, alreadyLinked = false, notFound = false, found = null, linkRequested = false)) }
    fun findEditSecondFollowerCode() {
        val form = crewAccountsForm() ?: return
        val member = form.secondFollower ?: return
        val normalized = member.codeNormalized ?: return
        editCrewAccounts { it.copy(secondFollower = it.secondFollower?.copy(searching = true, notFound = false, found = null)) }
        scope.launch {
            val result = profileRepository.findUserByCode(normalized).awaitResult()
            ui.update { it.copy(error = (result as? Response.Failure)?.error?.toConsoleError()) }
            editCrewAccounts { current ->
                val owner = (result as? Response.Success)?.data
                val linked = owner != null && !accountsAvailable(current.selectedAccounts() + owner.uid, current.participantId)
                val member = current.secondFollower
                if (current.chronicleMode == ChronicleMode.PAPER || member?.codeNormalized != normalized) {
                    current.copy(secondFollower = member?.copy(searching = false))
                } else current.copy(
                    secondFollower = member.copy(searching = false, found = owner?.let { FoundAccount(it.uid, it.displayName, "Email", isArbiter = race?.isArbiter(it.uid) == true) }, notFound = result is Response.Success && owner == null, alreadyLinked = linked),
                )
            }
        }
    }
    fun linkEditSecondFollowerCode() {
        val form = crewAccountsForm() ?: return
        val member = form.secondFollower ?: return
        val account = member.found ?: return
        if (!member.canLink || form.chronicleMode == ChronicleMode.PAPER) return
        if (hasArbiterConflict(listOf(account.uid))) return
        if (!accountsAvailable(form.selectedAccounts() + account.uid, form.participantId)) {
            editCrewAccounts { it.copy(secondFollower = member.copy(found = null, alreadyLinked = true)) }
            return
        }
        val selected = member.copy(linkRequested = true, name = member.name.ifBlank { account.displayName })
        editCrewAccounts { it.copy(secondFollower = selected, secondFollowerNameError = if (selected.name.isBlank()) Strings.enterName else null) }
    }

    fun cancelEditSecondFollowerLink() = editCrewAccounts { it.copy(secondFollower = it.secondFollower?.clearAccountSelection()) }
    fun unlinkEditSecondFollower() {
        val f = crewAccountsForm() ?: return
        val m = f.secondFollower ?: return
        if (!m.canUnlink) return
        editCrewAccounts { it.copy(secondFollower = it.secondFollower?.copy(unlinkRequested = true, code = "", found = null, notFound = false)) }
    }

    fun cancelEditSecondFollowerUnlink() = editCrewAccounts { it.copy(secondFollower = it.secondFollower?.clearLookupState()) }

    @OptIn(ExperimentalUuidApi::class)
    fun confirmCrewAccounts() {
        val form = crewAccountsForm() ?: return
        if (!form.canSave) return
        val editedMembers = listOfNotNull(form.leader, form.follower, form.secondFollower)
        val removesAccount = editedMembers.any { it.unlinkRequested } ||
            participants.firstOrNull { it.id == form.participantId }?.members.orEmpty().any { stored ->
                stored.uid != null && editedMembers.none { it.memberId == stored.id }
            }
        if (removesAccount && accountRemovalLocked(form.participantId)) {
            ui.update { it.copy(error = ConsoleError.Other(Strings.crewAccountRemovalLocked)) }
            return
        }
        if (hasArbiterConflict(form.selectedAccounts())) return
        if (!accountsAvailable(form.selectedAccounts(), form.participantId)) {
            ui.update { it.copy(error = ConsoleError.Other(Strings.accountAlreadyLinkedToRace)) }
            return
        }
        dismissError()
        editCrewAccounts { it.copy(saving = true) }
        scope.launch {
            val number = form.number.trim().toIntOrNull() ?: return@launch
            val members = buildList<CrewMember> {
                add(form.leader.toCrewMember())
                form.follower?.let { add(it.toCrewMember()) }
                form.secondFollower?.let { add(it.toCrewMember()) }
            }
            val participant = Participant(
                id = form.participantId,
                raceNumber = number,
                members = members,
                chronicleMode = form.chronicleMode,
            ).withMemberIds { Uuid.random().toString() }
            val saveResult = raceRepository.saveParticipant(raceId, participant).awaitResult()
            if (saveResult is Response.Failure) {
                editCrewAccounts { it.copy(saving = false, numberError = when (saveResult.error) {
                    AppError.AlreadyExists -> Strings.crewNumberTaken
                    else -> null
                }) }
                if (saveResult.error != AppError.AlreadyExists) ui.update { it.copy(error = saveResult.error.toConsoleError()) }
                return@launch
            }
            suspend fun applyPendingAccountChange(
                member: CrewMemberEditForm,
                memberId: String,
                update: (((CrewMemberEditForm) -> CrewMemberEditForm)) -> Unit,
            ): Boolean {
                val current = member
                if (current.unlinkRequested && current.uid != null && !current.linkRequested) {
                    val unlink = raceRepository.unlinkMember(raceId, form.participantId, memberId).awaitResult()
                    if (unlink is Response.Failure) {
                        update { it.copy(unlinking = false) }
                        editCrewAccounts { it.copy(saving = false) }
                        ui.update { it.copy(error = unlink.error.toConsoleError()) }
                        return false
                    }
                    update { it.copy(uid = null, accountName = null, unlinkRequested = false, unlinking = false) }
                }
                if (current.linkRequested) {
                    val owner = current.found ?: return false
                    val link = raceRepository.linkMemberByCode(raceId, form.participantId, memberId, current.code).awaitResult()
                    if (link is Response.Failure) {
                        update { it.copy(linking = false) }
                        editCrewAccounts { it.copy(saving = false) }
                        ui.update { it.copy(error = link.error.toParticipantLinkError()) }
                        return false
                    }
                    update { it.copy(uid = owner.uid, accountName = owner.displayName, code = "", found = null, notFound = false, linkRequested = false, unlinkRequested = false, linking = false) }
                }
                return true
            }
            val leaderId = participant.members.first { it.role == MemberRole.LEADER }.id
            if (!applyPendingAccountChange(form.leader, leaderId) { change -> editCrewAccounts { it.copy(leader = change(it.leader)) } }) return@launch
            val followerIds = participant.members.filter { it.role == MemberRole.FOLLOWER }.map { it.id }
            form.follower?.let { member ->
                if (!applyPendingAccountChange(member, followerIds[0]) { change -> editCrewAccounts { it.copy(follower = it.follower?.let(change)) } }) return@launch
            }
            form.secondFollower?.let { member ->
                if (!applyPendingAccountChange(member, followerIds[1]) { change -> editCrewAccounts { it.copy(secondFollower = it.secondFollower?.let(change)) } }) return@launch
            }
            val contactResult = raceRepository.saveParticipantContact(
                raceId, form.participantId, ParticipantContact(form.phone.trim().takeIf { it.isNotEmpty() }),
            ).awaitResult()
            if (contactResult is Response.Failure) {
                editCrewAccounts { it.copy(saving = false) }
                ui.update { it.copy(error = contactResult.error.toConsoleError()) }
                return@launch
            }
            ui.update { it.copy(dialog = null, error = null) }
        }
    }

    private fun CrewMemberEditForm.toCrewMember(): CrewMember = CrewMember(
        role = role,
        name = name.trim(),
        sex = sex,
        uid = uid, // keep existing links
        id = memberId,
    )

    private fun crewAccountsForm(): CrewAccountsForm? = (ui.value.dialog as? ParticipantsDialog.CrewAccounts)?.form

    private fun editCrewAccounts(change: (CrewAccountsForm) -> CrewAccountsForm) = ui.update { state ->
        val dialog = state.dialog as? ParticipantsDialog.CrewAccounts ?: return@update state
        state.copy(dialog = ParticipantsDialog.CrewAccounts(change(dialog.form).copy(dirty = true)))
    }

    // =========== Publish dialog ===========

    fun openPublish() {
        val content = state.value.content
        val count = when (content) {
            is ParticipantsContent.Loaded -> content.rows.size
            else -> 0
        }
        ui.update { it.copy(dialog = ParticipantsDialog.Publish(PublishDialogData(crewCount = count))) }
    }

    fun confirmPublish() {
        val dialog = ui.value.dialog as? ParticipantsDialog.Publish ?: return
        if (dialog.data.publishing) return
        ui.update { state ->
            val d = state.dialog as? ParticipantsDialog.Publish ?: return@update state
            state.copy(dialog = ParticipantsDialog.Publish(d.data.copy(publishing = true)), busy = true)
        }
        scope.launch {
            val result = raceRepository.publishParticipants(raceId).awaitResult()
            ui.update { state ->
                val newError = (result as? Response.Failure)?.error?.toConsoleError()
                state.copy(busy = false, dialog = null, error = newError)
            }
        }
    }

    // =========== Delete participant ===========

    fun requestDeleteParticipant(participantId: String) {
        if (accountRemovalLocked(participantId)) return
        ui.update { it.copy(dialog = ParticipantsDialog.Delete(participantId)) }
    }

    fun confirmDeleteParticipant(participantId: String) {
        if (ui.value.dialog != ParticipantsDialog.Delete(participantId)) return
        write(closeDialog = true) {
            raceRepository.deleteParticipant(raceId, participantId).awaitResult()
        }
    }

    // =========== Helpers ===========

    private fun write(
        closeDialog: Boolean = false,
        onSuccess: () -> Unit = {},
        operation: suspend () -> Response<Unit>,
    ) {
        if (ui.value.busy) return
        ui.update { it.copy(busy = true, error = null) }
        scope.launch {
            val result: Response<Unit> = operation()
            ui.update { state ->
                state.copy(
                    busy = false,
                    dialog = if (closeDialog) null else state.dialog,
                    error = (result as? Response.Failure)?.error?.toConsoleError(),
                )
            }
            if (result is Response.Success) onSuccess()
        }
    }
}

private fun CrewMemberForm.clearAccountSelection() = copy(
    code = "", searching = false, found = null, notFound = false, alreadyLinked = false, linking = false, linkRequested = false,
)

private fun CrewMemberEditForm.clearLookupState() = copy(
    code = "", searching = false, found = null, notFound = false, alreadyLinked = false, linking = false, unlinking = false, linkRequested = false, unlinkRequested = false,
)

private fun CrewMemberEditForm.clearAccountSelection() = clearLookupState()

internal fun AppError.toParticipantLinkError(): ConsoleError = when (this) {
    AppError.AlreadyExists -> ConsoleError.Other(Strings.accountAlreadyLinkedToRace)
    AppError.AccountRequired -> ConsoleError.Other(Strings.accountCannotBeLinked)
    AppError.NotFound -> ConsoleError.Other(Strings.inviteCodeUnavailable)
    is AppError.NetworkError -> if (message.contains("already linked", ignoreCase = true)) {
        ConsoleError.Other(Strings.accountAlreadyLinkedToRace)
    } else toConsoleError()
    else -> toConsoleError()
}

/** Flow that emits current time every minute (for relative timestamps). */
fun minuteTicker(): Flow<Instant> = kotlinx.coroutines.flow.flow {
    while (true) {
        emit(kotlin.time.Clock.System.now())
        kotlinx.coroutines.delay(60_000)
    }
}.flowOn(kotlinx.coroutines.Dispatchers.Default)
