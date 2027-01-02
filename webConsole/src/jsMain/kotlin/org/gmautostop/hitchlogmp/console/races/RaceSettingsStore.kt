package org.gmautostop.hitchlogmp.console.races

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.model.race.ArbiterInfo
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.InviteCodeOwner
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.repository.ProfileRepository
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.time.Instant

/** «Добавить арбитра» (design: AddArbiter, phone: m-AddArbiter). */
data class AddArbiterForm(
    val code: String = "",
    val searching: Boolean = false,
    /** The account of the code, shown for checking before adding. */
    val found: InviteCodeOwner? = null,
    /** «Код не найден». */
    val notFound: Boolean = false,
    /** The account is already an arbiter of this race. */
    val alreadyArbiter: Boolean = false,
    val contact: String = "",
    val adding: Boolean = false,
    val error: ConsoleError? = null,
) {
    val canAdd: Boolean get() = found != null && !alreadyArbiter && !adding
}

sealed interface SettingsDialog {
    /** «Опубликовать гонку?» / «Закрыть гонку?» (design: RaceStatusDialog). */
    data class ChangeStatus(val action: StatusAction) : SettingsDialog

    /** «Удалить черновик «…»?» (design: RaceDeleteDialog). */
    data class Lifecycle(val cancel: Boolean, val count: Int) : SettingsDialog

    data class AddArbiter(val form: AddArbiterForm) : SettingsDialog
}

sealed interface RaceSettingsContent {
    data object Loading : RaceSettingsContent
    data class Loaded(val view: RaceSettingsView) : RaceSettingsContent
    data class Error(val error: ConsoleError) : RaceSettingsContent
}

data class RaceSettingsState(
    val content: RaceSettingsContent = RaceSettingsContent.Loading,
    /** Contacts being edited, by arbiter uid; saved on leaving the field. */
    val contactDrafts: Map<String, String> = emptyMap(),
    val dialog: SettingsDialog? = null,
    /** A write is running: status, public page, delete. */
    val busy: Boolean = false,
    /** Last failed write, shown until dismissed. */
    val error: ConsoleError? = null,
)

/**
 * Settings of one race: status, public page, arbiters, deletion. One store per open screen:
 * [scope] is the screen's and is cancelled when the screen closes.
 */
class RaceSettingsStore(
    private val raceId: String,
    private val uid: String,
    private val raceRepository: RaceRepository,
    private val profileRepository: ProfileRepository,
    private val scope: CoroutineScope,
    private val navigate: (ConsoleRoute) -> Unit,
    now: Flow<Instant> = minuteTicker(),
) {
    private val ui = MutableStateFlow(RaceSettingsState())

    /** Latest race as read, for writes that take the whole race (updateRace). */
    private var race: Race? = null

    val state: StateFlow<RaceSettingsState> = combine(
        raceRepository.observeRace(raceId).onEach { (it as? Response.Success)?.let { r -> race = r.data } },
        raceRepository.observeCheckpoints(raceId).onStart { emit(Response.Loading()) },
        now,
        ui,
    ) { raceResponse, checkpoints, time, uiState ->
        val content = when (raceResponse) {
            is Response.Loading -> RaceSettingsContent.Loading
            is Response.Failure -> RaceSettingsContent.Error(raceResponse.error.toConsoleError())
            is Response.Success -> RaceSettingsContent.Loaded(
                raceResponse.data.toSettingsView((checkpoints as? Response.Success<List<Checkpoint>>)?.data, uid, time)
            )
        }
        uiState.copy(content = content)
    }.stateIn(scope, SharingStarted.Eagerly, RaceSettingsState())

    fun dismissError() = ui.update { it.copy(error = null) }

    fun closeDialog() = ui.update { state ->
        val busyDialog = state.busy ||
            (state.dialog as? SettingsDialog.AddArbiter)?.form?.let { it.adding || it.searching } == true
        if (busyDialog) state else state.copy(dialog = null)
    }

    // ----- status -----

    fun requestStatusChange(action: StatusAction) = ui.update { it.copy(dialog = SettingsDialog.ChangeStatus(action)) }

    fun confirmStatusChange() {
        val dialog = ui.value.dialog as? SettingsDialog.ChangeStatus ?: return
        write(closeDialog = true) { raceRepository.setRaceStatus(raceId, dialog.action.target).awaitResult() }
    }

    // ----- public page -----

    fun setPublicPage(enabled: Boolean) {
        val current = race ?: return
        if (current.publicPage == enabled) return
        val view = (state.value.content as? RaceSettingsContent.Loaded)?.view ?: return
        if (enabled && !view.canEnablePublicPage) return
        write { raceRepository.updateRace(current.copy(publicPage = enabled)).awaitResult() }
    }

    // ----- delete -----

    fun requestDelete() = requestLifecycle(cancel = false)

    fun requestCancellation() = requestLifecycle(cancel = true)

    private fun requestLifecycle(cancel: Boolean) {
        write {
            when (val result = raceRepository.linkedChronicleCount(raceId).awaitResult()) {
                is Response.Success -> {
                    ui.update { it.copy(dialog = SettingsDialog.Lifecycle(cancel, result.data)) }
                    Response.Success(Unit)
                }
                is Response.Failure -> Response.Failure(result.error)
                is Response.Loading -> error("The lifecycle count response is still loading")
            }
        }
    }

    fun confirmDelete() = confirmLifecycle(cancel = false)

    fun confirmCancellation() = confirmLifecycle(cancel = true)

    private fun confirmLifecycle(cancel: Boolean) {
        val dialog = ui.value.dialog as? SettingsDialog.Lifecycle ?: return
        if (dialog.cancel != cancel || (!cancel && dialog.count != 0)) return
        write(closeDialog = true, onSuccess = { if (!cancel) navigate(ConsoleRoute.Races) }) {
            if (cancel) raceRepository.cancelRace(raceId).awaitResult()
            else raceRepository.deleteRace(raceId).awaitResult()
        }
    }

    // ----- arbiters -----

    fun onContactChange(arbiterUid: String, value: String) =
        ui.update { it.copy(contactDrafts = it.contactDrafts + (arbiterUid to value)) }

    /** Leaving the contact field: saves it if it changed. */
    fun saveContact(arbiterUid: String) {
        val draft = ui.value.contactDrafts[arbiterUid] ?: return
        val info = race?.arbiterInfo?.get(arbiterUid) ?: ArbiterInfo()
        if (draft.trim() == info.contact.orEmpty()) {
            ui.update { it.copy(contactDrafts = it.contactDrafts - arbiterUid) }
            return
        }
        scope.launch {
            val result = raceRepository.updateArbiterInfo(raceId, arbiterUid, info.copy(contact = draft.trim())).awaitResult()
            ui.update { state ->
                when (result) {
                    is Response.Failure -> state.copy(error = result.error.toConsoleError())
                    // The race snapshot shows the saved value now.
                    else -> state.copy(contactDrafts = state.contactDrafts - arbiterUid)
                }
            }
        }
    }

    fun removeArbiter(arbiterUid: String) {
        write { raceRepository.removeArbiter(raceId, arbiterUid).awaitResult() }
    }

    fun addSelfAsArbiter() {
        val view = (state.value.content as? RaceSettingsContent.Loaded)?.view ?: return
        if (!view.canAddSelfAsArbiter || ui.value.dialog != null) return
        write {
            // Use the same ownership proof and participant check as a manual invitation.
            val code = when (val result = profileRepository.ensureInviteCode().awaitResult()) {
                is Response.Success -> result.data
                is Response.Failure -> return@write Response.Failure(result.error)
                is Response.Loading -> error("Unexpected loading state")
            }
            if (race?.isArbiter(uid) == true) return@write Response.Success(Unit)
            raceRepository.addArbiterByCode(raceId, code).awaitResult()
        }
    }

    fun openAddArbiter() = ui.update { it.copy(dialog = SettingsDialog.AddArbiter(AddArbiterForm())) }

    fun onCodeChange(value: String) = editAddArbiter { form ->
        if (form.searching || form.adding) form else AddArbiterForm(code = value)
    }

    fun onNewArbiterContactChange(value: String) = editAddArbiter { it.copy(contact = value) }

    /** «Найти»: looks the code up and shows whose it is. */
    fun findCode() {
        val form = addArbiterForm() ?: return
        if (form.searching || form.adding) return
        if (InviteCode.normalize(form.code) == null) {
            editAddArbiter { it.copy(notFound = true, found = null) }
            return
        }
        editAddArbiter { it.copy(searching = true, notFound = false, found = null, alreadyArbiter = false, error = null) }
        scope.launch {
            val result = profileRepository.findUserByCode(form.code).awaitResult()
            if (result is Response.Failure) ui.update { it.copy(error = result.error.toConsoleError()) }
            editAddArbiter { current ->
                if (result is Response.Success) {
                    val owner = result.data
                    current.copy(
                        searching = false,
                        found = owner,
                        notFound = owner == null,
                        alreadyArbiter = owner != null && race?.isArbiter(owner.uid) == true,
                    )
                } else {
                    current.copy(searching = false)
                }
            }
        }
    }

    /** «Добавить»: adds the arbiter by the code, then saves the contact if one was typed. */
    fun addArbiter() {
        val form = addArbiterForm() ?: return
        val owner = form.found ?: return
        if (!form.canAdd) return
        editAddArbiter { it.copy(adding = true, error = null) }
        scope.launch {
            val added = raceRepository.addArbiterByCode(raceId, form.code).awaitResult()
            if (added is Response.Failure) {
                val notFound = added.error == AppError.NotFound
                editAddArbiter {
                    it.copy(adding = false, notFound = notFound, error = if (notFound) null else added.error.toConsoleError())
                }
                return@launch
            }
            val contact = form.contact.trim()
            if (contact.isNotEmpty()) {
                val saved = raceRepository.updateArbiterInfo(
                    raceId, owner.uid, ArbiterInfo(name = owner.displayName, contact = contact),
                ).awaitResult()
                if (saved is Response.Failure) ui.update { it.copy(error = saved.error.toConsoleError()) }
            }
            ui.update { it.copy(dialog = null) }
        }
    }

    private fun addArbiterForm(): AddArbiterForm? = (ui.value.dialog as? SettingsDialog.AddArbiter)?.form

    private fun editAddArbiter(change: (AddArbiterForm) -> AddArbiterForm) = ui.update { state ->
        val dialog = state.dialog as? SettingsDialog.AddArbiter ?: return@update state
        state.copy(dialog = SettingsDialog.AddArbiter(change(dialog.form)))
    }

    private fun write(
        closeDialog: Boolean = false,
        onSuccess: () -> Unit = {},
        operation: suspend () -> Response<Unit>,
    ) {
        if (ui.value.busy) return
        ui.update { it.copy(busy = true, error = null) }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = try {
                operation()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                console.error("Unexpected error updating race settings", error)
                ui.update { state ->
                    state.copy(
                        dialog = if (closeDialog) null else state.dialog,
                        error = ConsoleError.Unexpected,
                    )
                }
                return@launch
            } finally {
                ui.update { it.copy(busy = false) }
            }
            ui.update { state ->
                state.copy(
                    dialog = if (closeDialog) null else state.dialog,
                    error = (result as? Response.Failure)?.error?.toConsoleError(),
                )
            }
            if (result is Response.Success) onSuccess()
        }
    }
}
