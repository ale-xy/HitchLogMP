package org.gmautostop.hitchlogmp.ui.recordedit

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.Clock
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.gmautostop.hitchlogmp.dateFormat
import org.gmautostop.hitchlogmp.dateTimeFormat
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.logic.FinishLockDecision
import org.gmautostop.hitchlogmp.domain.logic.checkFinishLock
import org.gmautostop.hitchlogmp.domain.logic.chronicleTimeZone
import org.gmautostop.hitchlogmp.domain.logic.effectiveFinishMode
import org.gmautostop.hitchlogmp.domain.logic.minutesBetween
import org.gmautostop.hitchlogmp.domain.logic.sortCheckpointsForLegend
import org.gmautostop.hitchlogmp.domain.logic.suggestNextCheckpoints
import org.gmautostop.hitchlogmp.domain.model.CheckpointMark
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.model.race.FinishMode
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.parseFlexibleTime
import org.gmautostop.hitchlogmp.timeFormat
import org.gmautostop.hitchlogmp.ui.races.observeChronicleAuthors
import org.lighthousegames.logging.logging

/**
 * Callback interface for EditRecordScreen interactions.
 * Groups all user actions that modify record state.
 */
interface EditRecordCallbacks {
    fun updateDate(date: String)
    fun updateTime(time: TextFieldValue)
    fun updateText(text: String)
    fun updateMeeting(participantId: String?, rawNumber: String?) {}
    fun updateMarks(marks: List<CheckpointMark>) {}
    fun selectCheckpoint(checkpointId: String) {}
    fun adjustDate(days: Int)
    fun adjustTime(minutes: Int)
    fun setTimeToNow()
    fun save()
    fun delete()
}

/** Placeholder until the chronicle (and so its time zone) is loaded; never shown or saved. */
private val PLACEHOLDER_RECORD = HitchLogRecord(time = LocalDateTime(1970, 1, 1, 0, 0))

data class EditRecordUiState(
    val record: HitchLogRecord = PLACEHOLDER_RECORD,
    val dateText: String = "",
    val timeValue: TextFieldValue = TextFieldValue(""),
    val validationError: String? = null,
    val isLoading: Boolean = true,
    val error: AppError? = null,
    val raceId: String = "",
    val ownParticipantId: String? = null,
    val publishedParticipants: List<PublicParticipant> = emptyList(),
    val checkpoints: List<Checkpoint> = emptyList(),
    val suggestedCheckpoints: List<Checkpoint> = emptyList(),
    val finishCheckpoint: Checkpoint? = null,
    val finishLegendLoading: Boolean = false,
    val raceFinished: Boolean = false,
    val chroniclesPublished: Boolean = false,
    val waitingForRace: Boolean = false,
    val chronicleAccessible: Boolean = true,
    val isWriting: Boolean = false,
    val today: LocalDate = PLACEHOLDER_RECORD.time.date,
    
    // REST_OFF banner data (null if not applicable)
    val restOnTime: LocalDateTime? = null,
    val restElapsedMinutes: Int? = null,
    
    // Original time for reset functionality (null for new records)
    val originalTime: LocalDateTime? = null,
    
    // Derived validation state
    val canSave: Boolean = false
) {
    internal fun isOwnCrewNumber(rawNumber: String?): Boolean {
        val number = rawNumber?.trim()?.removePrefix("№")?.trim()?.toIntOrNull() ?: return false
        return publishedParticipants.any { it.id == ownParticipantId && it.raceNumber == number }
    }

    val canEditFields: Boolean
        get() = chronicleAccessible && !waitingForRace && !chroniclesPublished &&
            (!raceFinished || (record.type == HitchLogRecordType.FINISH && record.id.isNotBlank()))

    val canDelete: Boolean
        get() = canEditFields && !raceFinished && record.id.isNotBlank()

    val finishMode: FinishMode?
        get() = when {
            record.finishCondition != null -> FinishMode.CONDITION
            record.checkpointCode != null -> FinishMode.CHECKPOINT
            else -> finishCheckpoint?.let { it.finishMode ?: FinishMode.CHECKPOINT }
        }
}

class EditRecordViewModel(
    private val repository: Repository,
    private val logId: String,
    private val recordId: String? = null,
    private val itemType: HitchLogRecordType = HitchLogRecordType.FREE_TEXT,
    raceRepository: RaceRepository? = null,
    private val observePublicParticipants: (String) -> Flow<Response<List<PublicParticipant>>> = { flowOf(Response.Success(emptyList())) },
    private val observeCheckpoints: (String) -> Flow<Response<List<Checkpoint>>>,
    private val observeRace: (String) -> Flow<Response<Race>> = { flowOf(Response.Success(Race(id = it))) },
): ViewModel(), EditRecordCallbacks {

    val uiState: StateFlow<EditRecordUiState>
        field = MutableStateFlow(EditRecordUiState())

    val recordAuthors = (raceRepository?.let { repository.observeChronicleAuthors(logId, it) }
        ?: flowOf(emptyMap())).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val navigationEventChannel = Channel<Unit>(Channel.CONFLATED)
    val navigationEvent: Flow<Unit> = navigationEventChannel.receiveAsFlow()
    
    // For REST_OFF real-time clock
    private val _currentTime = MutableStateFlow(Clock.System.now())
    
    // For time normalization debouncing
    private var timeNormalizationJob: Job? = null
    private var recordWriteJob: Job? = null

    // The chronicle's zone: record times are entered and shown in it. Set before the form is shown
    // (isLoading stays true until then).
    private var timeZone: TimeZone = TimeZone.currentSystemDefault()

    private fun now(): LocalDateTime = Clock.System.now().toLocalDateTime(timeZone)

    init {
        viewModelScope.launch {
            var recordLoaded = false
            repository.getLog(logId).distinctUntilChanged { before, after ->
                if (before is Response.Success && after is Response.Success) {
                    before.data.raceId == after.data.raceId &&
                        before.data.participantId == after.data.participantId &&
                        before.data.timeZone == after.data.timeZone
                } else {
                    before == after
                }
            }.collectLatest { logResponse ->
                when (logResponse) {
                    is Response.Success -> {
                        val chronicle = logResponse.data
                        timeZone = chronicle.chronicleTimeZone
                        uiState.update {
                            it.copy(
                                raceId = chronicle.raceId,
                                ownParticipantId = chronicle.participantId,
                                publishedParticipants = emptyList(),
                                checkpoints = emptyList(),
                                suggestedCheckpoints = emptyList(),
                                finishCheckpoint = null,
                                finishLegendLoading = chronicle.isRaceLog &&
                                    itemType == HitchLogRecordType.FINISH && recordId.isNullOrBlank(),
                                waitingForRace = chronicle.isRaceLog,
                                chronicleAccessible = true,
                                chroniclesPublished = false,
                                raceFinished = false,
                                today = now().date,
                            )
                        }
                        if (!recordLoaded) {
                            recordLoaded = true
                            loadRecord()
                        } else {
                            validateAndUpdateState()
                        }
                        if (chronicle.isRaceLog) observeRaceRecord(chronicle)
                    }
                    is Response.Failure -> {
                        log.e { "Failed to load chronicle $logId: ${logResponse.error.displayMessage}" }
                        uiState.update { it.copy(chronicleAccessible = false, isLoading = false, canSave = false, error = logResponse.error) }
                    }
                    is Response.Loading -> Unit
                }
            }
        }
    }

    private suspend fun observeRaceRecord(chronicle: HitchLog) = coroutineScope {
        launch {
            observeRace(chronicle.raceId).collect { response ->
                if (response is Response.Success) {
                    uiState.update {
                        it.copy(
                            waitingForRace = false,
                            chroniclesPublished = response.data.chroniclesPublishedAt != null,
                        )
                    }
                    validateAndUpdateState()
                }
            }
        }
        launch {
            repository.getLogRecords(logId).collect { response ->
                if (response is Response.Success) {
                    val finished = response.data.any { !it.deleted && it.type == HitchLogRecordType.FINISH }
                    uiState.update { it.copy(raceFinished = finished) }
                    validateAndUpdateState()
                }
            }
        }
        launch {
            val type = uiState.first { !it.isLoading }.record.type
            if (type == HitchLogRecordType.CHECKPOINT) {
                launch {
                    combine(observeCheckpoints(chronicle.raceId), repository.getLogRecords(logId)) { legend, records ->
                        val points = (legend as? Response.Success)?.data ?: return@combine null
                        val checkpoints = sortCheckpointsForLegend(points.filter { it.code != FINISH_CODE })
                        val entries = (records as? Response.Success)?.data
                        val originalId = entries?.firstOrNull { it.id == recordId }?.checkpointId
                        val history = entries?.filterNot { it.id == recordId }
                        val visitedIds = history.orEmpty()
                            .filter { !it.deleted && it.type == HitchLogRecordType.CHECKPOINT }
                            .mapNotNull { it.checkpointId }
                            .toSet()
                        val available = checkpoints.filter { it.id == originalId || it.id !in visitedIds }
                        available to history?.let { suggestNextCheckpoints(available, it) }
                    }.collect { result ->
                        if (result != null) {
                            val (checkpoints, suggestions) = result
                            uiState.update { state ->
                                state.copy(checkpoints = checkpoints, suggestedCheckpoints = suggestions.orEmpty())
                            }
                        }
                    }
                }
            }
            if (type == HitchLogRecordType.FINISH) {
                launch {
                    observeCheckpoints(chronicle.raceId).collect { response ->
                        if (response !is Response.Loading) {
                            uiState.update { state ->
                                state.copy(
                                    finishCheckpoint = (response as? Response.Success)?.data
                                        ?.firstOrNull { it.code == FINISH_CODE } ?: state.finishCheckpoint,
                                    finishLegendLoading = false,
                                )
                            }
                            validateAndUpdateState()
                        }
                    }
                }
            }
            if (type in setOf(HitchLogRecordType.FINISH, HitchLogRecordType.MEET, HitchLogRecordType.CHECKPOINT)) {
                observePublicParticipants(chronicle.raceId).collect { response ->
                    if (response is Response.Success) {
                        uiState.update { it.copy(publishedParticipants = response.data) }
                    }
                }
            }
        }
    }

    override fun selectCheckpoint(checkpointId: String) {
        uiState.update { state ->
            if (!state.canEditFields || state.isWriting || state.record.type != HitchLogRecordType.CHECKPOINT ||
                state.record.checkpointId == checkpointId
            ) return@update state
            val checkpoint = state.checkpoints.firstOrNull { it.id == checkpointId } ?: return@update state
            state.copy(record = state.record.copy(
                checkpointId = checkpoint.id,
                checkpointCode = checkpoint.code,
                checkpointDescription = checkpoint.description,
            ))
        }
    }

    override fun updateMeeting(participantId: String?, rawNumber: String?) {
        uiState.update { state ->
            if (participantId != null && participantId == state.ownParticipantId) return@update state
            if (state.isOwnCrewNumber(rawNumber)) return@update state
            if (state.record.meetParticipantId == participantId && state.record.meetRawNumber == rawNumber) {
                return@update state
            }
            val crew = state.publishedParticipants.firstOrNull { it.id == participantId }
            state.copy(record = state.record.copy(
                meetParticipantId = participantId,
                meetRawNumber = rawNumber,
                meetNumber = crew?.raceNumber?.toString(),
                meetNames = crew?.personNames()?.joinToString("\n"),
            ))
        }
    }

    override fun updateMarks(marks: List<CheckpointMark>) {
        uiState.update { it.copy(record = it.record.copy(marks = marks)) }
    }

    private fun loadRecord() {
        if (recordId.isNullOrEmpty()) {
            val newRecord = HitchLogRecord(time = now(), type = itemType)
            uiState.value = uiState.value.copy(
                record = newRecord,
                dateText = dateFormat.format(newRecord.time.date),
                timeValue = TextFieldValue(timeFormat.format(newRecord.time.time)),
                isLoading = false,
                originalTime = null  // New record, no original time
            )
            validateAndUpdateState()
        } else {
            viewModelScope.launch {
                repository.getRecord(logId, recordId).distinctUntilChanged().collect { response ->
                    uiState.update { current ->
                        when (response) {
                            is Response.Loading -> current.copy(isLoading = true, error = null)
                            is Response.Success -> current.copy(
                                record = response.data,
                                dateText = dateFormat.format(response.data.time.date),
                                timeValue = TextFieldValue(timeFormat.format(response.data.time.time)),
                                isLoading = false,
                                originalTime = response.data.time  // Store original time for reset
                            )
                            is Response.Failure -> current.copy(isLoading = false, error = response.error)
                        }
                    }
                    // Validate after each state update
                    if (response !is Response.Loading) {
                        validateAndUpdateState()
                    }
                }
            }
        }

        // REST_OFF banner logic
        if (itemType == HitchLogRecordType.REST_OFF) {
            viewModelScope.launch {
                repository.getLogRecords(logId).collect { response ->
                    when (response) {
                        is Response.Success -> {
                            val restOnRecord = response.data
                                .filter { it.type == HitchLogRecordType.REST_ON }
                                .maxByOrNull { it.time }
                            
                            if (restOnRecord != null) {
                                // Start real-time clock updates
                                viewModelScope.launch {
                                    while (true) {
                                        _currentTime.value = Clock.System.now()
                                        delay(60_000) // Update every minute
                                    }
                                }
                                
                                // Combine restOn + currentTime to compute elapsed
                                combine(_currentTime, uiState) { now, state ->
                                    val nowLocal = now.toLocalDateTime(timeZone)
                                val elapsed = minutesBetween(restOnRecord.time, nowLocal)
                                uiState.update { 
                                    it.copy(
                                        restOnTime = restOnRecord.time,
                                        restElapsedMinutes = elapsed.toInt()
                                    )
                                }
                                    Unit
                                }.launchIn(viewModelScope)
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    private fun validateAndUpdateState() {
        log.d { "validateAndUpdateState() called - dateText=${uiState.value.dateText}, timeText=${uiState.value.timeValue.text}, isLoading=${uiState.value.isLoading}" }
        
        val dateValid = try {
            LocalDate.parse(uiState.value.dateText, dateFormat)
            log.d { "Date parsed successfully" }
            true
        } catch (e: Exception) {
            log.e(err = e) { "Date parse failed" }
            false
        }
        
        val timeValid = try {
            val parsed = parseFlexibleTime(uiState.value.timeValue.text)
            log.d { "Time parsed successfully: $parsed" }
            parsed != null
        } catch (e: Exception) {
            log.e(err = e) { "Time parse failed" }
            false
        }
        
        val validationError = when {
            !dateValid && !timeValid -> "Неверный формат даты и времени"
            !dateValid -> "Неверный формат даты"
            !timeValid -> "Неверный формат времени"
            else -> null
        }
        
        val state = uiState.value
        val canSave = validationError == null && !state.isLoading && !state.isWriting &&
            !state.finishLegendLoading && state.canEditFields

        log.d { "Validation result: dateValid=$dateValid, timeValid=$timeValid, isLoading=${uiState.value.isLoading}, canSave=$canSave" }

        uiState.update {
            it.copy(
                validationError = validationError,
                canSave = canSave
            )
        }
        
        log.d { "State updated: canSave=${uiState.value.canSave}" }
    }

    override fun updateDate(date: String) {
        uiState.update { it.copy(dateText = date) }
        validateAndUpdateState()
    }

    override fun updateTime(time: TextFieldValue) {
        // Update immediately for responsive typing (preserve cursor position)
        uiState.update { it.copy(timeValue = time) }
        
        // Cancel previous normalization job
        timeNormalizationJob?.cancel()
        
        // Schedule normalization after 500ms
        timeNormalizationJob = viewModelScope.launch {
            delay(500)
            normalizeAndValidateTime()
        }
    }
    
    private fun normalizeAndValidateTime() {
        val currentTimeText = uiState.value.timeValue.text
        val parsed = parseFlexibleTime(currentTimeText)
        
        if (parsed != null) {
            // Normalize to HH:mm format
            val normalized = timeFormat.format(parsed)
            if (normalized != currentTimeText) {
                // Set cursor to end after normalization
                uiState.update { it.copy(timeValue = TextFieldValue(normalized, TextRange(normalized.length))) }
            }
        }
        
        // Always validate after normalization attempt
        validateAndUpdateState()
    }

    override fun updateText(text: String) {
        uiState.update { it.copy(record = it.record.copy(text = text)) }
    }

    override fun adjustDate(days: Int) {
        val current = try {
            dateTimeFormat.parse("${uiState.value.dateText} ${uiState.value.timeValue.text}")
        } catch (e: Exception) {
            log.e(err = e) { "Failed to parse date for adjustment: ${uiState.value.dateText} ${uiState.value.timeValue.text}" }
            now()
        }
        
        val adjusted = current.date.plus(days, DateTimeUnit.DAY)
        val newDateTime = LocalDateTime(adjusted, current.time)
        
        uiState.update { 
            it.copy(dateText = dateFormat.format(newDateTime.date))
        }
        validateAndUpdateState()
    }

    override fun adjustTime(minutes: Int) {
        val current = try {
            dateTimeFormat.parse("${uiState.value.dateText} ${uiState.value.timeValue.text}")
        } catch (e: Exception) {
            log.e(err = e) { "Failed to parse time for adjustment: ${uiState.value.dateText} ${uiState.value.timeValue.text}" }
            now()
        }
        
        val adjusted = current.toInstant(timeZone)
            .plus(minutes, DateTimeUnit.MINUTE, timeZone)
            .toLocalDateTime(timeZone)
        
        uiState.update { 
            it.copy(
                dateText = dateFormat.format(adjusted.date),
                timeValue = TextFieldValue(timeFormat.format(adjusted.time))
            )
        }
        validateAndUpdateState()
    }

    override fun setTimeToNow() {
        val current = uiState.value
        val targetTime = if (current.originalTime != null) {
            // Editing existing record - reset to original time
            current.originalTime
        } else {
            // New record - set to current time
            now()
        }
        
        uiState.update { 
            it.copy(
                dateText = dateFormat.format(targetTime.date),
                timeValue = TextFieldValue(timeFormat.format(targetTime.time))
            )
        }
        validateAndUpdateState()
    }

    override fun save() {
        log.d { "save() called" }
        val current = uiState.value
        if (current.isLoading || current.finishLegendLoading || recordWriteJob?.isActive == true) return
        log.d { "Current state: canSave=${current.canSave}, dateText=${current.dateText}, timeText=${current.timeValue.text}, recordId=${current.record.id}" }
        
        val recordToSave = try {
            val parsedTime = parseFlexibleTime(current.timeValue.text)
                ?: throw IllegalArgumentException("Invalid time format")
            val parsedDate = LocalDate.parse(current.dateText, dateFormat)
            val dateTime = LocalDateTime(parsedDate, parsedTime)
            val record = current.record
            val selectedFinish = current.finishCheckpoint?.takeIf {
                record.type == HitchLogRecordType.FINISH && record.id.isBlank()
            }
            if (selectedFinish == null) record.copy(time = dateTime)
            else when (selectedFinish.finishMode ?: FinishMode.CHECKPOINT) {
                FinishMode.CHECKPOINT -> record.copy(
                    time = dateTime,
                    checkpointId = selectedFinish.id,
                    checkpointCode = selectedFinish.code,
                    checkpointDescription = selectedFinish.description,
                )
                FinishMode.CONDITION -> record.copy(
                    time = dateTime,
                    checkpointId = selectedFinish.id,
                    finishCondition = selectedFinish.description,
                )
            }
        } catch (e: IllegalArgumentException) {
            log.e(err = e) { "Failed to parse date/time: ${current.dateText} ${current.timeValue.text}" }
            uiState.update { it.copy(isLoading = false, error = AppError.ParseError("date/time")) }
            return
        }
        
        writeRecord(recordToSave, deleting = false)
    }

    override fun delete() {
        val current = uiState.value
        if (current.record.id.isNotBlank()) writeRecord(current.record, deleting = true)
    }

    private fun writeRecord(record: HitchLogRecord, deleting: Boolean) {
        if (!uiState.value.chronicleAccessible || uiState.value.isLoading || recordWriteJob?.isActive == true) return
        recordWriteJob = viewModelScope.launch {
            uiState.update { it.copy(isWriting = true, canSave = false, error = null) }
            val guardError = checkWrite(record, deleting)
            val result = if (guardError != null) {
                Response.Failure(guardError)
            } else {
                val write = if (deleting) repository.deleteRecord(logId, record) else repository.saveRecord(logId, record)
                write.first { it !is Response.Loading }
            }

            when (result) {
                is Response.Success -> {
                    uiState.update { it.copy(isWriting = false) }
                    navigationEventChannel.send(Unit)
                }
                is Response.Failure -> {
                    uiState.update { it.copy(isWriting = false, error = result.error) }
                    validateAndUpdateState()
                }
                is Response.Loading -> Unit
            }
        }
    }

    private suspend fun checkWrite(record: HitchLogRecord, deleting: Boolean): AppError? {
        val chronicle = repository.getLog(logId).first { it !is Response.Loading }
        val raceId = when (chronicle) {
            is Response.Success -> chronicle.data.raceId
            is Response.Failure -> return chronicle.error
            is Response.Loading -> return AppError.NotFound
        }
        if (raceId.isBlank()) return null

        val race = observeRace(raceId).first { it !is Response.Loading }
        val chroniclesPublished = when (race) {
            is Response.Success -> race.data.chroniclesPublishedAt != null
            is Response.Failure -> return race.error
            is Response.Loading -> return AppError.NotFound
        }
        val error = checkLatestFinish(record, deleting, chroniclesPublished = chroniclesPublished)
        if (error != AppError.RaceFinishModeUnavailable) return error

        val checkpoints = observeCheckpoints(raceId).first { it !is Response.Loading }
        val finishMode = when (checkpoints) {
            is Response.Success -> effectiveFinishMode(checkpoints.data) ?: return AppError.RaceFinishModeUnavailable
            is Response.Failure -> return checkpoints.error
            is Response.Loading -> return AppError.RaceFinishModeUnavailable
        }
        // A teammate may have changed the log while the legend was loading.
        return checkLatestFinish(record, deleting, finishMode)
    }

    private suspend fun checkLatestFinish(
        record: HitchLogRecord,
        deleting: Boolean,
        finishMode: FinishMode? = null,
        chroniclesPublished: Boolean = false,
    ): AppError? = when (val latest = repository.getLogRecords(logId).first { it !is Response.Loading }) {
        is Response.Success -> {
            // An offline FINISH can acquire its server timestamp while its editor is open.
            val current = latest.data.firstOrNull { it.id == record.id && it.type == HitchLogRecordType.FINISH }
            val proposal = current?.let {
                record.copy(edited = it.edited, authorUid = it.authorUid, serverCreatedAt = it.serverCreatedAt)
            } ?: record
            when (checkFinishLock(
                latest.data, proposal, deleting, finishMode,
                chroniclesPublished = chroniclesPublished || uiState.value.chroniclesPublished,
            )) {
                FinishLockDecision.ALLOW -> null
                FinishLockDecision.LOCKED -> AppError.RaceChronicleFinished
                FinishLockDecision.PUBLISHED -> AppError.RaceChroniclePublished
                FinishLockDecision.NEEDS_FINISH_MODE -> AppError.RaceFinishModeUnavailable
            }
        }
        is Response.Failure -> latest.error
        is Response.Loading -> AppError.NotFound
    }
    
    companion object {
        private val log = logging()
    }
}
