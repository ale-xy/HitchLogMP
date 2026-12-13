package org.gmautostop.hitchlogmp.console.races

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.races.ConsoleError
import org.gmautostop.hitchlogmp.console.races.LegendItem
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.logic.effectiveStatus
import org.gmautostop.hitchlogmp.domain.logic.generateLegendText
import org.gmautostop.hitchlogmp.domain.logic.parseCoordinates
import org.gmautostop.hitchlogmp.domain.logic.sortCheckpointsForLegend
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.model.race.FinishMode
import org.gmautostop.hitchlogmp.domain.model.race.Legend
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase
import org.gmautostop.hitchlogmp.domain.repository.ProfileRepository
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.time.Instant
import kotlin.time.Duration.Companion.minutes

/**
 * Legend editing screen. Sections: Start, Checkpoints, Finish, Closures, Rest/KVP/SB, Arbiter, Additional info, Map.
 * Each section can be dirty independently; leaving a dirty section shows a confirmation dialog.
 * LegendText dialog generates plain text from the structured legend.
 */
sealed interface LegendDialog {
    data object UnsavedBlock : LegendDialog
    data class LegendText(val text: String) : LegendDialog
}

data class LegendState(
    val content: LegendContent = LegendContent.Loading,
    val draft: LegendDraft? = null,
    /** Dirty flag per section; cleared when the section is saved. */
    val dirty: Map<String, Boolean> = emptyMap(),
    val dialog: LegendDialog? = null,
    /** A write is running: save legend. */
    val busy: Boolean = false,
    /** Last failed write, shown until dismissed. */
    val error: ConsoleError? = null,
    val errorSection: String? = null,
    val validationError: String? = null,
    val validationSection: String? = null,
    val validationField: String? = null,
    val touchedFields: Set<String> = emptySet(),
    val calendarDraft: String = "",
    val calendarOpen: Boolean = false,
    /** Section currently shown as an editor. */
    val editingSection: String? = null,
)

data class LegendDraft(
    val startAt: Instant?,
    val startDateText: String,
    val startTimeText: String,
    val startPlace: String,
    val startType: String,
    val startCoords: String,
    val closures: List<String>,
    val closuresNote: String,
    val restMinutes: Int?,
    val restParts: Int?,
    val restPartsText: String,
    val controlTimeMinutes: Int?,
    val safetyDeadline: Instant?,
    val safetyDeadlineText: String,
    val restTimeText: String,
    val controlTimeHoursText: String,
    val arbiterText: String,
    val freeText: String,
    val mapUrl: String,
    val finishDescription: String,
    val finishCoordinates: String,
    val finishMode: FinishMode,
    val checkpointDrafts: Map<String, Checkpoint> = emptyMap(),
    val addingCheckpoint: Boolean = false,
    val deletedCheckpointIds: Set<String> = emptySet(),
)

sealed interface LegendContent {
    data object Loading : LegendContent
    data class Loaded(val view: LegendView) : LegendContent
    data class Error(val error: ConsoleError) : LegendContent
}

data class LegendView(
    val raceId: String,
    val number: Int?,
    val name: String,
    /** Start date for the race's header in the menu, `dd.MM.yyyy`; null — not set. */
    val startDate: String?,
    val startAt: Instant?,
    val legend: Legend,
    val checkpoints: List<Checkpoint>,
    /** Whether the user is a manager (creator or arbiter). */
    val isManager: Boolean,
    /** Effective race phase for the header caption. */
    val phase: RacePhase,
    /** Race time zone (IANA ID). */
    val timeZone: String,
    val kind: org.gmautostop.hitchlogmp.domain.model.race.RaceKind,
)

/** Section keys for dirty tracking. */
object LegendSection {
    const val START = "start"
    const val CHECKPOINTS = "checkpoints"
    const val FINISH = "finish"
    const val CLOSURES = "closures"
    const val REST = "rest"
    const val ARBITER = "arbiter"
    const val ADDITIONAL = "additional"
    const val MAP = "map"
    val all = listOf(START, CHECKPOINTS, FINISH, CLOSURES, REST, ARBITER, ADDITIONAL, MAP)

    /** Display name for each section, used in the unsaved changes dialog. */
    fun displayName(section: String): String = when (section) {
        START -> Strings.legendStart
        CHECKPOINTS -> Strings.legendCheckpoints
        FINISH -> Strings.legendFinish
        CLOSURES -> Strings.legendClosures
        REST -> Strings.legendRest
        ARBITER -> Strings.legendArbiter
        ADDITIONAL -> Strings.legendAdditional
        MAP -> Strings.legendMap
        else -> section
    }
}

/**
 * Legend store: one per open screen; scope ends with the screen.
 * Loads race + checkpoints; saves legend block by block.
 */
class LegendStore(
    private val raceId: String,
    private val uid: String,
    private val raceRepository: RaceRepository,
    private val profileRepository: ProfileRepository,
    private val scope: CoroutineScope,
    private val navigate: (ConsoleRoute) -> Unit,
    now: Flow<Instant> = minuteTicker(),
) {
    private val ui = MutableStateFlow(LegendState())

    /** Latest race as read, for writes. */
    private var race: Race? = null
    /** Latest checkpoints as read, for the view. */
    private var checkpoints: List<Checkpoint>? = null
    private var cachedDraft: LegendDraft? = null
    private var routeAfterSave: ConsoleRoute? = null
    private var editAfterSave: String? = null

    val state: StateFlow<LegendState> = combine(
        raceRepository.observeRace(raceId).onEach { (it as? Response.Success)?.let { r -> race = r.data } },
        raceRepository.observeCheckpoints(raceId).onStart { emit(Response.Loading()) }.onEach { (it as? Response.Success)?.let { c -> checkpoints = c.data } },
        now,
        ui,
    ) { raceResponse, checkpointsResponse, time, uiState ->
        val content = when (raceResponse) {
            is Response.Loading -> LegendContent.Loading
            is Response.Failure -> LegendContent.Error(raceResponse.error.toConsoleError())
            is Response.Success -> {
                val r = raceResponse.data
                val isManager = r.isManager(uid)
                val loadedCheckpoints = (checkpointsResponse as? Response.Success<List<Checkpoint>>)?.data ?: emptyList()
                val sortedCps = sortCheckpointsForLegend(loadedCheckpoints)
                val draft = uiState.draft ?: cachedDraft ?: r.toLegendDraft(loadedCheckpoints).also { cachedDraft = it }
                LegendContent.Loaded(LegendView(
                    raceId = r.id,
                    number = r.number,
                    name = r.name.trim(),
                    startDate = r.startAt?.formatDate(r.zone()),
                    startAt = r.startAt,
                    legend = r.legend,
                    checkpoints = sortedCps,
                    isManager = isManager,
                    phase = effectiveStatus(r, time),
                    timeZone = r.timeZone,
                    kind = r.kind,
                ))
            }
        }
        uiState.copy(content = content, draft = uiState.draft ?: cachedDraft ?: (raceResponse as? Response.Success<Race>)?.data?.toLegendDraft(checkpoints ?: emptyList()))
    }.stateIn(scope, SharingStarted.Eagerly, LegendState())

    fun dismissError() = ui.update { it.copy(error = null) }
    fun setCalendarDraft(value: String) = ui.update { it.copy(calendarDraft = value) }
    fun openCalendar(value: String) = ui.update { it.copy(calendarDraft = value, calendarOpen = true) }
    fun closeCalendar() = ui.update { it.copy(calendarOpen = false) }
    fun dismissValidationError() = ui.update { it.copy(validationError = null, validationSection = null, validationField = null) }

    private fun setValidationError(section: String, message: String) = ui.update {
        it.copy(validationError = message, validationSection = section, validationField = null)
    }

    private fun setFieldValidationError(section: String, field: String, message: String) = ui.update {
        it.copy(validationError = message, validationSection = section, validationField = field, touchedFields = it.touchedFields + field)
    }

    fun touchField(field: String) = ui.update { it.copy(touchedFields = it.touchedFields + field) }

    fun clearFieldValidation(field: String) = ui.update { state ->
        if (state.validationField == field) state.copy(validationError = null, validationSection = null, validationField = null) else state
    }

    fun editSection(section: String) = ui.update { it.copy(editingSection = section, touchedFields = emptySet()) }

    fun requestEditSection(section: String) {
        val current = ui.value.editingSection
        if (current == null || current == section) {
            editSection(section)
            return
        }
        requestLeaveSection(
            fromSection = current,
            toSection = LegendSection.displayName(section),
            onStay = {},
            onDiscard = { resetDraft(current); editSection(section) },
            onSave = { editAfterSave = section; saveDraft(current) },
        )
    }

    fun finishEditing(section: String) = ui.update { state ->
        if (state.editingSection == section) state.copy(editingSection = null) else state
    }

    fun editDraft(edit: LegendDraft.() -> LegendDraft) {
        ui.update { state ->
            val draft = state.draft ?: cachedDraft ?: return@update state
            draft.edit().also { cachedDraft = it }.let {
                state.copy(draft = it, validationError = null, validationSection = null, validationField = null)
            }
        }
    }

    fun resetDraft(section: String) {
        val r = race ?: return
        val base = r.toLegendDraft(checkpoints.orEmpty())
        editDraft { when (section) {
            LegendSection.START -> copy(startAt = base.startAt, startDateText = base.startDateText, startTimeText = base.startTimeText, startPlace = base.startPlace, startType = base.startType, startCoords = base.startCoords)
            LegendSection.CHECKPOINTS -> copy(checkpointDrafts = emptyMap(), addingCheckpoint = false, deletedCheckpointIds = emptySet())
            LegendSection.FINISH -> copy(finishDescription = base.finishDescription, finishCoordinates = base.finishCoordinates, finishMode = base.finishMode)
            LegendSection.CLOSURES -> copy(closures = base.closures, closuresNote = base.closuresNote)
            LegendSection.REST -> copy(restMinutes = base.restMinutes, restTimeText = base.restTimeText, restParts = base.restParts, restPartsText = base.restPartsText, controlTimeMinutes = base.controlTimeMinutes, controlTimeHoursText = base.controlTimeHoursText, safetyDeadline = base.safetyDeadline, safetyDeadlineText = base.safetyDeadlineText)
            LegendSection.ARBITER -> copy(arbiterText = base.arbiterText)
            LegendSection.ADDITIONAL -> copy(freeText = base.freeText)
            LegendSection.MAP -> copy(mapUrl = base.mapUrl)
            else -> this
        } }
        clearDirty(section)
        finishEditing(section)
    }

    fun setAddingCheckpoint(value: Boolean) = editDraft {
        if (!value) copy(addingCheckpoint = false)
        else {
            val key = "new-${checkpointDrafts.size + 1}"
            copy(checkpointDrafts = checkpointDrafts + (key to Checkpoint()), addingCheckpoint = false)
        }
    }

    fun editCheckpointDraft(key: String, checkpoint: Checkpoint) = editDraft {
        copy(checkpointDrafts = checkpointDrafts + (key to checkpoint))
    }

    fun checkpointDraft(checkpoint: Checkpoint, key: String = checkpoint.id.ifBlank { "new" }): Checkpoint =
        ui.value.draft?.checkpointDrafts?.get(key) ?: checkpoint

    fun removeCheckpointDraft(checkpoint: Checkpoint, key: String) = editDraft {
        if (checkpoint.id.isBlank()) copy(checkpointDrafts = checkpointDrafts - key)
        else copy(checkpointDrafts = checkpointDrafts - key, deletedCheckpointIds = deletedCheckpointIds + checkpoint.id)
    }

    /** Validate every changed row before writing the checkpoint block. */
    fun saveCheckpoints() {
        val draft = ui.value.draft ?: return
        if (ui.value.busy) return
        val edited = draft.checkpointDrafts.values
        for ((draftKey, checkpoint) in draft.checkpointDrafts) if (checkpoint.coordinates.isNotBlank() && parseCoordinates(checkpoint.coordinates) == null) {
            setFieldValidationError(LegendSection.CHECKPOINTS, "checkpointCoordinates:$draftKey", Strings.legendCoordinatesInvalid); return
        }
        val normalized = edited.map { cp -> cp.copy(code = cp.code.trim().uppercase(), coordinates = cp.coordinates.trim().takeIf { it.isNotEmpty() }?.let(::parseCoordinates)?.canonical().orEmpty()) }
        val codes = normalized.map { it.code }
        if (normalized.any { !CHECKPOINT_CODE.matches(it.code) || it.code == FINISH_CODE }) {
            setValidationError(LegendSection.CHECKPOINTS, Strings.legendCheckpointCodeInvalid); return
        }
        val unchanged = checkpoints.orEmpty().filter { cp -> cp.id !in draft.deletedCheckpointIds && edited.none { it.id == cp.id } }
        if (codes.distinct().size != codes.size || codes.any { code -> unchanged.any { it.code.equals(code, true) } }) {
            setValidationError(LegendSection.CHECKPOINTS, Strings.legendCheckpointCodeDuplicate); return
        }
        ui.update { it.copy(busy = true, error = null, validationError = null, validationSection = null) }
        scope.launch {
            var failure: Response.Failure<*>? = null
            for (checkpoint in normalized) {
                val result = raceRepository.saveCheckpoint(raceId, checkpoint.copy(group = checkpoint.code.takeWhile(Char::isDigit).toIntOrNull())).awaitResult()
                if (result is Response.Failure) { failure = result; break }
            }
            if (failure == null) for (id in draft.deletedCheckpointIds) {
                val result = raceRepository.deleteCheckpoint(raceId, id).awaitResult()
                if (result is Response.Failure) { failure = result; break }
            }
            ui.update { it.copy(busy = false, error = failure?.error?.toConsoleError(), errorSection = if (failure != null) LegendSection.CHECKPOINTS else null, dirty = if (failure == null) it.dirty - LegendSection.CHECKPOINTS else it.dirty, draft = if (failure == null) it.draft?.copy(checkpointDrafts = emptyMap(), deletedCheckpointIds = emptySet()) else it.draft) }
            if (failure == null) finishEditing(LegendSection.CHECKPOINTS)
        }
    }

    fun closeDialog() = ui.update { state ->
        val busyDialog = state.busy
        if (busyDialog) state else state.copy(dialog = null)
    }

    /** Marks [section] as dirty (user edited it). */
    fun markDirty(section: String) {
        if (ui.value.dirty[section] != true) {
            ui.update { it.copy(dirty = it.dirty + (section to true)) }
        }
    }

    /** Clears dirty flag for [section] (saved successfully). */
    fun clearDirty(section: String) {
        ui.update { it.copy(dirty = it.dirty - section) }
    }

    /** Whether there are any unsaved changes. */
    fun hasUnsaved(): Boolean = ui.value.dirty.any { it.value }

    fun requestNavigation(route: ConsoleRoute, destination: String) {
        val section = ui.value.dirty.entries.firstOrNull { it.value }?.key
        if (section == null) {
            navigate(route)
            return
        }
        requestLeaveSection(
            fromSection = section,
            toSection = destination,
            onStay = {},
            onDiscard = { resetDraft(section); finishEditing(section); navigate(route) },
            onSave = { routeAfterSave = route; saveDraft(section) },
        )
    }

    private fun saveDraft(section: String) {
        val draft = ui.value.draft ?: return
        when (section) {
            LegendSection.START -> saveStartFromDraft(draft)
            LegendSection.FINISH -> saveFinish(draft.finishDescription, draft.finishCoordinates, draft.finishMode)
            LegendSection.CLOSURES -> saveClosures(draft.closures, draft.closuresNote)
            LegendSection.REST -> saveRestFromDraft(draft)
            LegendSection.ARBITER -> saveArbiterText(draft.arbiterText)
            LegendSection.ADDITIONAL -> saveAdditional(draft.freeText)
            LegendSection.MAP -> saveMap(draft.mapUrl)
            LegendSection.CHECKPOINTS -> {
                if (draft.checkpointDrafts.isEmpty()) {
                    ui.update { it.copy(dirty = it.dirty - section) }
                    completeNavigation()
                } else {
                    val edited = draft.checkpointDrafts.values
                    val invalidCoordinates = draft.checkpointDrafts.entries.firstOrNull { (_, checkpoint) -> checkpoint.coordinates.isNotBlank() && parseCoordinates(checkpoint.coordinates) == null }
                    if (invalidCoordinates != null) {
                        setFieldValidationError(LegendSection.CHECKPOINTS, "checkpointCoordinates:${invalidCoordinates.key}", Strings.legendCoordinatesInvalid)
                        return
                    }
                    val duplicated = edited.groupBy { it.code.trim().uppercase() }.any { (code, group) ->
                        code.isBlank() || code == FINISH_CODE || group.size > 1 ||
                            checkpoints.orEmpty().any { existing -> existing.id !in edited.map { it.id } && existing.code.equals(code, ignoreCase = true) }
                    }
                    if (duplicated) {
                        setValidationError(LegendSection.CHECKPOINTS, Strings.legendCheckpointCodeDuplicate)
                        return
                    }
                    ui.update { it.copy(busy = true, error = null, validationError = null, validationSection = null) }
                    scope.launch {
                        var failed: Response.Failure<*>? = null
                        for ((_, checkpoint) in draft.checkpointDrafts) {
                            val code = checkpoint.code.trim().uppercase()
                            if (!CHECKPOINT_CODE.matches(code) || code == FINISH_CODE) {
                                setValidationError(LegendSection.CHECKPOINTS, Strings.legendCheckpointCodeInvalid)
                                ui.update { it.copy(busy = false) }
                                return@launch
                            }
                            val coords = checkpoint.coordinates.trim().takeIf { it.isNotEmpty() }?.let(::parseCoordinates)?.canonical().orEmpty()
                            val result = raceRepository.saveCheckpoint(raceId, checkpoint.copy(code = code, group = code.takeWhile(Char::isDigit).toIntOrNull(), coordinates = coords)).awaitResult()
                            if (result is Response.Failure) { failed = result; break }
                        }
                        if (failed == null) {
                            ui.update { it.copy(dirty = it.dirty - section, busy = false) }
                            completeNavigation()
                        } else ui.update { it.copy(error = failed!!.error.toConsoleError(), busy = false) }
                    }
                }
            }
        }
    }

    fun saveStartFromDraft() {
        val draft = state.value.draft ?: cachedDraft ?: return
        saveStartFromDraft(draft)
    }

    private fun saveStartFromDraft(draft: LegendDraft) {
        val instant = race?.let { parseLocalDateTime(draft.startDateText, draft.startTimeText, TimeZone.of(it.timeZone)) }
        if ((draft.startDateText.isNotBlank() || draft.startTimeText.isNotBlank()) && instant == null) {
            setFieldValidationError(LegendSection.START, "startAt", Strings.legendDateTimeInvalid); return
        }
        val coordinates = draft.startCoords.trim().takeIf { it.isNotEmpty() }?.let(::parseCoordinates)
        if (draft.startCoords.isNotBlank() && coordinates == null) {
            setFieldValidationError(LegendSection.START, "startCoords", Strings.legendCoordinatesInvalid); return
        }
        saveStart(instant, draft.startPlace, draft.startType, coordinates?.canonical().orEmpty())
    }

    fun saveRestFromDraft() {
        val draft = state.value.draft ?: cachedDraft ?: return
        saveRestFromDraft(draft)
    }

    fun controlEndPreview(draft: LegendDraft, raceKind: org.gmautostop.hitchlogmp.domain.model.race.RaceKind, timeZone: String): String? {
        if (raceKind != org.gmautostop.hitchlogmp.domain.model.race.RaceKind.PAIR) return null
        val zone = TimeZone.of(timeZone)
        val start = parseLocalDateTime(draft.startDateText, draft.startTimeText, zone) ?: return null
        if (draft.restTimeText.isBlank() || draft.controlTimeHoursText.isBlank()) return null
        val rest = parseClockMinutes(draft.restTimeText) ?: return null
        val controlMinutes = parseClockMinutes(draft.controlTimeHoursText) ?: return null
        return (start + (rest.toLong() + controlMinutes).minutes).formatDateTime(zone)
    }

    fun safetyDeadlineConflict(draft: LegendDraft): Boolean {
        val currentRace = race ?: return false
        val zone = TimeZone.of(currentRace.timeZone)
        val start = parseLocalDateTime(draft.startDateText, draft.startTimeText, zone) ?: currentRace.startAt
        val deadline = draft.safetyDeadlineText.takeIf { it.isNotBlank() }?.let { parseSafetyDeadline(it, zone) }
        return start != null && deadline != null && deadline < start
    }

    private fun saveRestFromDraft(draft: LegendDraft) {
        val rest = parseClockMinutes(draft.restTimeText)
        val controlMinutes = parseClockMinutes(draft.controlTimeHoursText)
        val restParts = if (rest == 0) null else draft.restPartsText.toIntOrNull()
        val deadline = if (draft.safetyDeadlineText.isBlank()) null else race?.let { parseSafetyDeadline(draft.safetyDeadlineText, TimeZone.of(it.timeZone)) }
        if (draft.restTimeText.isNotBlank() && rest == null) { setFieldValidationError(LegendSection.REST, "restTime", Strings.legendRestTimeInvalid); return }
        if (rest != null && rest > 0 && (restParts == null || restParts <= 0)) { setFieldValidationError(LegendSection.REST, "restParts", Strings.legendRestPartsRequired); return }
        if (rest != 0 && draft.restPartsText.isNotBlank() && (restParts == null || restParts <= 0)) { setFieldValidationError(LegendSection.REST, "restParts", Strings.legendRestPartsInvalid); return }
        if (draft.controlTimeHoursText.isNotBlank() && controlMinutes == null) { setFieldValidationError(LegendSection.REST, "controlTime", Strings.legendControlTimeInvalid); return }
        if (draft.safetyDeadlineText.isNotBlank() && deadline == null) { setFieldValidationError(LegendSection.REST, "safetyDeadline", Strings.legendSafetyDeadlineInvalid); return }
        val start = race?.startAt
        if (start != null && deadline != null && deadline < start) {
            setFieldValidationError(LegendSection.REST, "safetyDeadline", Strings.legendSafetyBeforeStart); return
        }
        saveRest(rest, restParts, controlMinutes, deadline)
    }

    private fun completeNavigation() {
        ui.value.editingSection?.let(::finishEditing)
        editAfterSave?.let { section ->
            editAfterSave = null
            editSection(section)
        }
        routeAfterSave?.let { route ->
            routeAfterSave = null
            navigate(route)
        }
    }

    /**
     * Requests to leave a dirty section; shows confirmation dialog if there are unsaved changes.
     * [fromSection] — the section the user is currently editing (the one with unsaved changes).
     * [toSection] — the section the user wants to open (used for the dialog text).
     * [onStay] — called if user chooses to stay.
     * [onLeave] — called if user chooses to discard or save.
     */
    fun requestLeaveSection(
        fromSection: String,
        toSection: String,
        onStay: () -> Unit,
        onDiscard: () -> Unit,
        onSave: () -> Unit,
    ) {
        if (ui.value.dirty[fromSection] != true) {
            onDiscard() // No unsaved changes, just leave
            return
        }
        ui.update { it.copy(dialog = LegendDialog.UnsavedBlock) }
        // Store callbacks in a temporary way - we'll handle via the dialog actions
        pendingLeave = LeaveCallbacks(onStay, onDiscard, onSave)
        pendingFromSection = fromSection
        pendingToSection = toSection
    }

    internal var pendingLeave: LeaveCallbacks? = null
    internal var pendingFromSection: String? = null
    internal var pendingToSection: String? = null

    internal data class LeaveCallbacks(
        val onStay: () -> Unit,
        val onDiscard: () -> Unit,
        val onLeave: () -> Unit,
    )

    /** Called when user chooses to stay on the dirty section. */
    fun stayOnSection() {
        pendingLeave?.onStay()
        clearPending()
        closeDialog()
    }

    /** Called when user discards unsaved changes for the section. */
    fun discardSection(section: String) {
        pendingLeave?.onDiscard()
        clearPending()
        resetDraft(section)
        ui.update { it.copy(dialog = null) }
    }

    /** Called when user saves the section before leaving. */
    fun saveSection(section: String) {
        pendingLeave?.onLeave()
        clearPending()
        closeDialog()
    }

    private fun clearPending() {
        pendingLeave = null
        pendingFromSection = null
        pendingToSection = null
    }

    /** Opens the LegendText dialog with the generated text. */
    fun openLegendText() {
        val r = race ?: return
        val cps = checkpoints ?: emptyList()
        val text = generateLegendText(r, r.legend, cps)
        ui.update { it.copy(dialog = LegendDialog.LegendText(text)) }
    }

    // ----- block save methods -----

    /** Saves the Start block. */
    fun saveStart(startAt: Instant?, startPlace: String, startType: String, startCoords: String) {
        val r = race ?: return
        val coordinates = startCoords.trim().takeIf { it.isNotEmpty() }?.let(::parseCoordinates)
        if (startCoords.isNotBlank() && coordinates == null) {
            setFieldValidationError(LegendSection.START, "startCoords", Strings.legendCoordinatesInvalid); return
        }
        val newLegend = r.legend.copy(
            startPlace = startPlace.trim(),
            startType = startType.trim(),
            startCoords = coordinates?.canonical().orEmpty(),
        )
        write(section = LegendSection.START, closeDialog = true, onSuccess = {
            val refreshed = r.copy(startAt = startAt, legend = newLegend).toLegendDraft(checkpoints.orEmpty())
            cachedDraft = refreshed
            ui.update { it.copy(draft = refreshed) }
            clearDirty(LegendSection.START); finishEditing(LegendSection.START)
        }) {
            raceRepository.updateRace(r.copy(startAt = startAt, legend = newLegend)).awaitResult()
        }
    }

    /** Manually saves a checkpoint. Coordinates are intentionally deferred to task 2.10. */
    fun saveCheckpoint(checkpoint: Checkpoint) {
        val code = checkpoint.code.trim().uppercase()
        if (!CHECKPOINT_CODE.matches(code) || code == FINISH_CODE) {
            setValidationError(LegendSection.CHECKPOINTS, Strings.legendCheckpointCodeInvalid)
            return
        }
        val existing = checkpoints.orEmpty()
        if (existing.any { it.id != checkpoint.id && it.code.equals(code, ignoreCase = true) }) {
            setValidationError(LegendSection.CHECKPOINTS, Strings.legendCheckpointCodeDuplicate)
            return
        }
        val coordinates = checkpoint.coordinates.trim().takeIf { it.isNotEmpty() }?.let(::parseCoordinates)
        if (checkpoint.coordinates.isNotBlank() && coordinates == null) {
            setFieldValidationError(LegendSection.CHECKPOINTS, "checkpointCoordinates:${checkpoint.id.ifBlank { "new" }}", Strings.legendCoordinatesInvalid); return
        }
        if (ui.value.busy) return
        val normalized = checkpoint.copy(code = code, group = code.takeWhile(Char::isDigit).toIntOrNull(), coordinates = coordinates?.canonical().orEmpty())
        ui.update { it.copy(busy = true, error = null, validationError = null, validationSection = null) }
        scope.launch {
            val result = raceRepository.saveCheckpoint(raceId, normalized).awaitResult()
            if (result is Response.Success) checkpoints = if (normalized.id.isBlank()) {
                (existing.filterNot { it.code == code } + normalized.copy(id = result.data))
            } else existing.map { if (it.id == normalized.id) normalized else it }
            ui.update { state -> state.copy(
                busy = false,
                error = (result as? Response.Failure)?.error?.toConsoleError(),
                errorSection = if (result is Response.Failure) LegendSection.CHECKPOINTS else null,
                dirty = if (result is Response.Success) state.dirty - LegendSection.CHECKPOINTS else state.dirty,
                editingSection = if (result is Response.Success && state.editingSection == LegendSection.CHECKPOINTS) null else state.editingSection,
                draft = state.draft?.copy(checkpointDrafts = state.draft.checkpointDrafts - (normalized.id.ifBlank { "new" }), addingCheckpoint = false),
            ) }
            if (result is Response.Success) completeNavigation()
        }
    }

    fun deleteCheckpoint(checkpoint: Checkpoint) {
        if (checkpoint.id.isBlank() || ui.value.busy) return
        ui.update { it.copy(busy = true, error = null, validationError = null, validationSection = null) }
        scope.launch {
            val result = raceRepository.deleteCheckpoint(raceId, checkpoint.id).awaitResult()
            if (result is Response.Success) checkpoints = checkpoints.orEmpty().filterNot { it.id == checkpoint.id }
            ui.update { state -> state.copy(
                busy = false,
                error = (result as? Response.Failure)?.error?.toConsoleError(),
                errorSection = if (result is Response.Failure) LegendSection.CHECKPOINTS else null,
                dirty = if (result is Response.Success) state.dirty - LegendSection.CHECKPOINTS else state.dirty,
                editingSection = if (result is Response.Success && state.editingSection == LegendSection.CHECKPOINTS) null else state.editingSection,
            ) }
            if (result is Response.Success) completeNavigation()
        }
    }

    /** Saves the Finish block (uses the finish checkpoint's description). */
    fun saveFinish(finishDescription: String, finishCoordinates: String, finishMode: FinishMode) {
        val coordinates = finishCoordinates.trim().takeIf { it.isNotEmpty() }?.let(::parseCoordinates)
        if (finishCoordinates.isNotBlank() && coordinates == null) {
            setFieldValidationError(LegendSection.FINISH, "finishCoordinates", Strings.legendCoordinatesInvalid); return
        }
        val finish = checkpoints.orEmpty().firstOrNull { it.code == FINISH_CODE }
            ?: Checkpoint(code = FINISH_CODE, finishMode = FinishMode.CONDITION)
        if (ui.value.busy) return
        ui.update { it.copy(busy = true, error = null, validationError = null, validationSection = null) }
        scope.launch {
            val result = raceRepository.saveCheckpoint(raceId, finish.copy(
                description = finishDescription.trim(),
                coordinates = coordinates?.canonical().orEmpty(),
                finishMode = finishMode,
            )).awaitResult()
            ui.update { state -> state.copy(
                busy = false,
                error = (result as? Response.Failure)?.error?.toConsoleError(),
                errorSection = if (result is Response.Failure) LegendSection.FINISH else null,
                dirty = if (result is Response.Success) state.dirty - LegendSection.FINISH else state.dirty,
                editingSection = if (result is Response.Success && state.editingSection == LegendSection.FINISH) null else state.editingSection,
            ) }
        }
    }

    /** Saves the Closures block. */
    fun saveClosures(closures: List<String>, closuresNote: String) {
        val r = race ?: return
        val newLegend = r.legend.copy(
            closures = closures.map { it.trim() }.filter { it.isNotEmpty() },
            closuresNote = closuresNote.trim(),
        )
        writeLegend(newLegend, LegendSection.CLOSURES)
    }

    /** Saves the Rest/KVP/SB block. */
    fun saveRest(
        restMinutes: Int?,
        restParts: Int?,
        controlTimeMinutes: Int?,
        safetyDeadline: Instant?,
    ) {
        val r = race ?: return
        val startAt = r.startAt
        if (startAt != null && safetyDeadline?.let { it < startAt } == true) {
            setValidationError(LegendSection.REST, Strings.legendSafetyBeforeStart); return
        }
        val newLegend = r.legend.copy(
            restMinutes = restMinutes,
            restParts = restParts,
            controlTimeMinutes = controlTimeMinutes,
            safetyDeadline = safetyDeadline,
        )
        // Recalculate controlEndsAt if startAt or controlTimeMinutes changed
        val newRace = r.copy(legend = newLegend)
        write(section = LegendSection.REST, closeDialog = true, onSuccess = {
            val refreshed = r.copy(legend = newLegend).toLegendDraft(checkpoints.orEmpty())
            cachedDraft = refreshed
            ui.update { it.copy(draft = refreshed) }
            clearDirty(LegendSection.REST); finishEditing(LegendSection.REST)
        }) {
            raceRepository.updateRace(newRace).awaitResult()
        }
    }

    /** Saves the Arbiter text block. */
    fun saveArbiterText(arbiterText: String) {
        val r = race ?: return
        val newLegend = r.legend.copy(arbiterText = arbiterText.trim())
        writeLegend(newLegend, LegendSection.ARBITER)
    }

    /** Saves the Additional info block. */
    fun saveAdditional(freeText: String) {
        val r = race ?: return
        val newLegend = r.legend.copy(freeText = freeText.trim())
        writeLegend(newLegend, LegendSection.ADDITIONAL)
    }

    /** Saves the Map block. */
    fun saveMap(mapUrl: String?) {
        val r = race ?: return
        val trimmed = mapUrl?.trim()
        if (!trimmed.isNullOrEmpty() && !isHttpUrl(trimmed)) {
            setFieldValidationError(LegendSection.MAP, "mapUrl", Strings.legendMapUrlInvalid); return
        }
        val newLegend = r.legend.copy(mapUrl = trimmed?.takeIf { it.isNotEmpty() })
        writeLegend(newLegend, LegendSection.MAP)
    }

    private fun writeLegend(newLegend: Legend, section: String) {
        val r = race ?: return
        write(section = section, closeDialog = true, onSuccess = { clearDirty(section); finishEditing(section) }) {
            raceRepository.updateRace(r.copy(legend = newLegend)).awaitResult()
        }
    }

    private fun Race.toLegendDraft(checkpoints: List<Checkpoint>): LegendDraft {
        val finish = checkpoints.firstOrNull { it.code == FINISH_CODE }
        return LegendDraft(
            startAt = startAt,
            startDateText = startAt?.let { it.toLocalDateTime(TimeZone.of(timeZone)).date.toString() }.orEmpty(),
            startTimeText = startAt?.let { it.toLocalDateTime(TimeZone.of(timeZone)).let { dt -> "${dt.hour.pad2()}:${dt.minute.pad2()}" } }.orEmpty(),
            startPlace = legend.startPlace,
            startType = legend.startType.ifBlank { Strings.legendDefaultStartType },
            startCoords = legend.startCoords,
            closures = legend.closures,
            closuresNote = legend.closuresNote,
            restMinutes = legend.restMinutes,
            restParts = legend.restParts,
            restPartsText = legend.restParts?.toString().orEmpty(),
            controlTimeMinutes = legend.controlTimeMinutes,
            safetyDeadline = legend.safetyDeadline,
            safetyDeadlineText = legend.safetyDeadline?.let { it.toLocalDateTime(TimeZone.of(timeZone)).toString().take(16) }.orEmpty(),
            restTimeText = legend.restMinutes?.let { "${it / 60}:${(it % 60).pad2()}" }.orEmpty(),
            controlTimeHoursText = legend.controlTimeMinutes?.let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}" }.orEmpty(),
            arbiterText = legend.arbiterText,
            freeText = legend.freeText,
            mapUrl = legend.mapUrl.orEmpty(),
            finishDescription = finish?.description.orEmpty(),
            finishCoordinates = finish?.coordinates.orEmpty(),
            finishMode = finish?.finishMode ?: FinishMode.CONDITION,
        )
    }

    private fun parseLocalDateTime(dateText: String, timeText: String, zone: TimeZone?): Instant? = try {
        if (dateText.isBlank() && timeText.isBlank()) null else {
            if (dateText.isBlank() || timeText.isBlank()) return null
            val parts = dateText.split('.')
            val clock = timeText.split(':')
            val date = if ('-' in dateText) LocalDate.parse(dateText) else if (dateText.length == 8 && dateText.all(Char::isDigit)) {
                LocalDate(dateText.substring(4, 8).toInt(), dateText.substring(2, 4).toInt(), dateText.substring(0, 2).toInt())
            } else {
                if (parts.size != 3 || parts[0].length != 2 || parts[1].length != 2 || parts[2].length != 4) return null
                LocalDate(parts[2].toInt(), parts[1].toInt(), parts[0].toInt())
            }
            if (clock.size != 2 || clock[0].length != 2 || clock[1].length != 2) return null
            LocalDateTime(date, kotlinx.datetime.LocalTime(clock[0].toInt(), clock[1].toInt())).toInstant(zone ?: return null)
        }
    } catch (_: Exception) { null }

    private fun parseSafetyDeadline(value: String, zone: TimeZone): Instant? = try {
        val parts = value.split('T', limit = 2)
        if (parts.size != 2) null else parseLocalDateTime(parts[0], parts[1], zone)
    } catch (_: Exception) { null }

    private fun parseClockMinutes(value: String): Int? = try {
        val parts = value.split(':')
        if (parts.size != 2 || parts[1].length != 2) null else {
            val hours = parts[0].toInt()
            val minutes = parts[1].toInt()
            val total = hours.toLong() * 60 + minutes
            if (hours < 0 || minutes !in 0..59 || total > Int.MAX_VALUE) null else total.toInt()
        }
    } catch (_: Exception) { null }

    private fun Int.pad2() = toString().padStart(2, '0')

    private fun isHttpUrl(value: String): Boolean {
        if (!value.startsWith("http://", true) && !value.startsWith("https://", true)) return false
        if (value.any(Char::isWhitespace)) return false
        val authority = value.substringAfter("://").substringBeforeAny('/', '?', '#')
        if (authority.isBlank() || authority.contains('@')) return false
        val authorityMatch = Regex("^(\\[[0-9A-Fa-f:]+\\]|[A-Za-z0-9](?:[A-Za-z0-9.-]*[A-Za-z0-9])?)(?::(\\d{1,5}))?$").matchEntire(authority) ?: return false
        val host = authorityMatch.groupValues[1]
        if (!host.startsWith("[")) {
            val labels = host.split('.')
            if (labels.any { it.isEmpty() || it.startsWith('-') || it.endsWith('-') }) return false
        }
        return authorityMatch.groupValues[2].toIntOrNull()?.let { it in 1..65535 } ?: authorityMatch.groupValues[2].isEmpty()
    }

    private fun String.substringBeforeAny(vararg chars: Char): String {
        val index = indexOfFirst { it in chars }
        return if (index < 0) this else substring(0, index)
    }

    private fun write(
        section: String? = null,
        closeDialog: Boolean = false,
        onSuccess: () -> Unit = {},
        operation: suspend () -> Response<Unit>,
    ) {
        if (ui.value.busy) return
        ui.update { it.copy(busy = true, error = null, errorSection = null, validationError = null, validationSection = null) }
        scope.launch {
            val result = operation()
            ui.update { state ->
                state.copy(
                    busy = false,
                    dialog = if (closeDialog) null else state.dialog,
                    error = (result as? Response.Failure)?.error?.toConsoleError(),
                    errorSection = if (result is Response.Failure) section else null,
                )
            }
            if (result is Response.Success) onSuccess()
            if (result is Response.Success) completeNavigation()
        }
    }

    companion object {
        private val CHECKPOINT_CODE = Regex("^(?:[0-9]+(?:[А-ЯЁ])?|[А-ЯЁ])$")
    }
}
