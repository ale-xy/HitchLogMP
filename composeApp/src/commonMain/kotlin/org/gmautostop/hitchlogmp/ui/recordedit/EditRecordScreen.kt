package org.gmautostop.hitchlogmp.ui.recordedit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.delete
import hitchlogmp.composeapp.generated.resources.edit_record_title
import hitchlogmp.composeapp.generated.resources.history
import hitchlogmp.composeapp.generated.resources.new_record_title
import hitchlogmp.composeapp.generated.resources.race_chronicle_finished
import hitchlogmp.composeapp.generated.resources.race_chronicle_published
import hitchlogmp.composeapp.generated.resources.record_waiting_for_sync
import hitchlogmp.composeapp.generated.resources.race_finish_mode_unavailable
import hitchlogmp.composeapp.generated.resources.record_author
import hitchlogmp.composeapp.generated.resources.record_author_read_only
import hitchlogmp.composeapp.generated.resources.race_checkpoint_title
import hitchlogmp.composeapp.generated.resources.checkpoint
import hitchlogmp.composeapp.generated.resources.finish
import hitchlogmp.composeapp.generated.resources.record_race_comment
import hitchlogmp.composeapp.generated.resources.save
import kotlinx.datetime.LocalDateTime
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.model.race.FinishMode
import org.gmautostop.hitchlogmp.ui.designsystem.components.DateFieldRow
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLLoadingState
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLRestHintBanner
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLSaveBar
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLTopBar
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLTypeChip
import org.gmautostop.hitchlogmp.ui.designsystem.components.NoteFieldRow
import org.gmautostop.hitchlogmp.ui.designsystem.components.TimeFieldRow
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLSpacing
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import org.gmautostop.hitchlogmp.ui.hitchlog.ChronicleAuthorAvatar
import org.gmautostop.hitchlogmp.ui.hitchlog.sampleRecord
import org.gmautostop.hitchlogmp.ui.races.ChronicleAuthor
import org.jetbrains.compose.resources.stringResource

@Composable
fun EditRecordScreen(
    viewModel: EditRecordViewModel,
    finish: () -> Unit,
    navigateToHistory: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authors by viewModel.recordAuthors.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    
    LaunchedEffect(uiState.isLoading, uiState.canEditFields) {
        val raceEditor = uiState.raceId.isNotBlank() && uiState.record.type in setOf(
            HitchLogRecordType.FINISH, HitchLogRecordType.MEET, HitchLogRecordType.CHECKPOINT,
        )
        if (!uiState.isLoading && !raceEditor && uiState.canEditFields) focusRequester.requestFocus()
    }
    
    LaunchedEffect(Unit) {
        viewModel.navigationEvent.collect { finish() }
    }
    
    EditRecordContent(
        state = uiState,
        callbacks = viewModel,
        onClose = finish,
        onHistory = navigateToHistory,
        focusRequester = focusRequester,
        author = uiState.record.authorUid?.let(authors::get),
    )
}

@Composable
private fun RecordAuthorField(author: ChronicleAuthor) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(colors.surface)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChronicleAuthorAvatar(author, size = 40.dp, fontSize = 17.sp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.record_author), style = HLTypography.labelMedium,
                    color = colors.onSurfaceVariant)
                Text(author.name, style = HLTypography.titleMedium, color = colors.onSurface)
            }
            Icon(Icons.Outlined.Lock, contentDescription = stringResource(Res.string.record_author_read_only),
                tint = colors.onSurfaceVariant)
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

@Composable
private fun EditRecordContent(
    state: EditRecordUiState,
    callbacks: EditRecordCallbacks,
    onClose: () -> Unit,
    onHistory: () -> Unit,
    focusRequester: FocusRequester,
    author: ChronicleAuthor? = null,
) {
    val isEditMode = state.record.id.isNotEmpty()
    val raceFinish = state.raceId.isNotBlank() && state.record.type == HitchLogRecordType.FINISH
    val raceMeeting = state.raceId.isNotBlank() && state.record.type == HitchLogRecordType.MEET
    val canEditRecordDetails = state.canEditFields && !state.isWriting
    val raceCheckpoint = state.raceId.isNotBlank() && state.record.type == HitchLogRecordType.CHECKPOINT
    val selectedCheckpoint = state.record.checkpointCode?.let {
        Checkpoint(id = state.record.checkpointId.orEmpty(), code = it, description = state.record.checkpointDescription.orEmpty())
    }
    val showsMarks = (raceCheckpoint && canEditRecordDetails) || (raceFinish && state.finishMode == FinishMode.CHECKPOINT)
    var checkpointSheetOpen by remember { mutableStateOf(false) }
    var meetingSheetOpen by remember { mutableStateOf(false) }
    var marksEditorOpen by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(canEditRecordDetails) {
        if (!canEditRecordDetails) {
            checkpointSheetOpen = false
            meetingSheetOpen = false
            marksEditorOpen = false
            focusManager.clearFocus()
        }
    }
    val title = if (isEditMode) {
        stringResource(Res.string.edit_record_title)
    } else {
        stringResource(Res.string.new_record_title)
    }
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
            // Top bar
            HLTopBar(
                title = title,
                onNavigateUp = onClose,
                navigationIcon = Icons.Default.Close,
                barHeight = if (raceFinish || raceMeeting || raceCheckpoint) 64.dp else 56.dp,
                actions = {
                    if (isEditMode && state.record.edited) {
                        IconButton(onClick = onHistory) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = stringResource(Res.string.history),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (state.canDelete && !state.isWriting) {
                        IconButton(onClick = { callbacks.delete() }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(Res.string.delete),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
            
            // Loading state
            if (state.isLoading) {
                HLLoadingState(
                    modifier = Modifier.weight(1f)
                )
            } else {
                // Scrollable content area
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Type chip strip
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        HLTypeChip(type = state.record.type)
                    }
                    
                    author?.let { RecordAuthorField(it) }
                    if (state.chroniclesPublished) {
                        Text(
                            stringResource(Res.string.race_chronicle_published),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (raceFinish && !isEditMode) {
                        FinishClosureNotice()
                    }

                    // REST_OFF banner (conditional)
                    if (state.restOnTime != null && state.restElapsedMinutes != null) {
                        HLRestHintBanner(
                            restOnTime = state.restOnTime,
                            elapsedMinutes = state.restElapsedMinutes
                        )
                    }
                    
                    // Date row
                    DateFieldRow(
                        dateText = state.dateText,
                        onDateChange = { callbacks.updateDate(it) },
                        onSubtract = { callbacks.adjustDate(-1) },
                        onAdd = { callbacks.adjustDate(1) },
                        readOnly = !canEditRecordDetails,
                    )
                    
                    // Time row
                    TimeFieldRow(
                        timeValue = state.timeValue,
                        timeError = null,
                        onTimeChange = { callbacks.updateTime(it) },
                        onSubtract = { callbacks.adjustTime(-1) },
                        onAdd = { callbacks.adjustTime(1) },
                        onShortcut = { minutes ->
                            if (minutes == 0) callbacks.setTimeToNow()
                            else callbacks.adjustTime(minutes)
                        },
                        readOnly = !canEditRecordDetails,
                    )
                    
                    if (raceMeeting) {
                        MeetingField(
                            state.record.meetNumber ?: state.record.meetRawNumber,
                            state.record.meetNames?.lineSequence()?.filter(String::isNotBlank)?.toList().orEmpty(),
                        ) {
                            if (canEditRecordDetails) meetingSheetOpen = true
                        }
                    }
                    if (raceFinish) {
                        val finish = if (isEditMode) {
                            Checkpoint(
                                code = state.record.checkpointCode ?: FINISH_CODE,
                                description = state.record.finishCondition ?: state.record.checkpointDescription.orEmpty(),
                                finishMode = state.finishMode,
                            )
                        } else state.finishCheckpoint
                        finish?.let { FinishLegendRow(it) }
                    }

                    if (raceCheckpoint) {
                        CheckpointField(selectedCheckpoint, onClick = if (canEditRecordDetails) {
                            { checkpointSheetOpen = true }
                        } else null)
                        if (selectedCheckpoint == null && canEditRecordDetails) {
                            CheckpointShortcuts(state.suggestedCheckpoints, callbacks::selectCheckpoint)
                        }
                    }

                    if (showsMarks) {
                        MarksSummaryField(
                            state.record.marks, state.publishedParticipants,
                            onClick = if (canEditRecordDetails) ({ marksEditorOpen = true }) else null,
                        )
                    }
                    NoteFieldRow(
                        placeholder = stringResource(
                            if (raceFinish || raceMeeting || raceCheckpoint) Res.string.record_race_comment
                            else recordFieldLabel(state.record.type)
                        ),
                        text = state.record.text,
                        onTextChange = { callbacks.updateText(it) },
                        focusRequester = focusRequester,
                        modifier = Modifier.fillMaxWidth(),
                        readOnly = !canEditRecordDetails,
                    )

                    // Bottom padding to ensure content can scroll above keyboard
                    Spacer(modifier = Modifier.height(HLSpacing.xxxl))
                }
                
                // Date/Time error message - attached above save bar
                if (state.validationError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = state.validationError,
                            style = HLTypography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                
                if (state.canEditFields || state.isWriting) {
                    HLSaveBar(
                        label = stringResource(if (state.isWriting) Res.string.record_waiting_for_sync else Res.string.save),
                        enabled = state.canSave,
                        onClick = { callbacks.save() }
                    )
                }
            }
        }
        
        if (checkpointSheetOpen && canEditRecordDetails) {
            CheckpointPickerSheet(
                checkpoints = state.checkpoints,
                suggested = state.suggestedCheckpoints,
                selectedId = state.record.checkpointId,
                onDismiss = { checkpointSheetOpen = false },
                onSelect = { id ->
                    callbacks.selectCheckpoint(id)
                    checkpointSheetOpen = false
                },
            )
        }
        if (meetingSheetOpen && canEditRecordDetails) {
            MeetingParticipantSheet(
                participants = state.publishedParticipants.filterNot { it.id == state.ownParticipantId },
                isOwnCrewNumber = state::isOwnCrewNumber,
                onDismiss = { meetingSheetOpen = false },
                onSelect = { id, number ->
                    callbacks.updateMeeting(id, number)
                    meetingSheetOpen = false
                },
            )
        }
        if (marksEditorOpen && showsMarks && canEditRecordDetails) {
            CheckpointMarksEditor(
                title = when {
                    raceFinish -> stringResource(Res.string.finish)
                    selectedCheckpoint != null -> stringResource(Res.string.race_checkpoint_title, selectedCheckpoint.code)
                    else -> stringResource(Res.string.checkpoint)
                },
                initialMarks = state.record.marks,
                participants = state.publishedParticipants,
                ownParticipantId = state.ownParticipantId,
                today = state.today,
                onClose = { marksEditorOpen = false },
                onDone = { marks ->
                    callbacks.updateMarks(marks)
                    marksEditorOpen = false
                },
            )
        }

        // Error display (overlay)
        state.error?.let { error ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(HLSpacing.md)
                    .align(Alignment.BottomCenter)
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(HLSpacing.md)
            ) {
                Text(
                    text = when (error) {
                        AppError.RaceChronicleFinished -> stringResource(Res.string.race_chronicle_finished)
                        AppError.RaceChroniclePublished -> stringResource(Res.string.race_chronicle_published)
                        AppError.RaceFinishModeUnavailable -> stringResource(Res.string.race_finish_mode_unavailable)
                        else -> error.displayMessage
                    },
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

// ── Previews ─────────────────────────────────────────────────────────────────

/**
 * Preview parameter provider for EditRecordScreen.
 * Provides different states: new LIFT, existing CHECKPOINT, REST_OFF with banner, validation errors, loading.
 */
private class EditRecordStateProvider : PreviewParameterProvider<EditRecordUiState> {
    override val values = sequenceOf(
        // New LIFT record
        EditRecordUiState(
            record = sampleRecord(id = "", type = HitchLogRecordType.LIFT),
            dateText = "29.04.2026",
            timeValue = TextFieldValue("14:30"),
            validationError = null,
            isLoading = false,
            error = null,
            restOnTime = null,
            restElapsedMinutes = null,
            canSave = true
        ),
        // Existing CHECKPOINT record with delete button
        EditRecordUiState(
            record = sampleRecord(
                id = "existing-id",
                type = HitchLogRecordType.CHECKPOINT,
                text = "КП-1 Сестрорецк"
            ),
            dateText = "29.04.2026",
            timeValue = TextFieldValue("14:30"),
            validationError = null,
            isLoading = false,
            error = null,
            restOnTime = null,
            restElapsedMinutes = null,
            canSave = true
        ),
        // REST_OFF with banner
        EditRecordUiState(
            record = sampleRecord(id = "", type = HitchLogRecordType.REST_OFF),
            dateText = "29.04.2026",
            timeValue = TextFieldValue("14:30"),
            validationError = null,
            isLoading = false,
            error = null,
            restOnTime = LocalDateTime(2026, 4, 29, 13, 45),
            restElapsedMinutes = 45,
            canSave = true
        ),
        // With validation errors
        EditRecordUiState(
            record = sampleRecord(id = "", type = HitchLogRecordType.LIFT),
            dateText = "32.13.2026",
            timeValue = TextFieldValue("25:99"),
            validationError = "Неверный формат даты и времени",
            isLoading = false,
            error = null,
            restOnTime = null,
            restElapsedMinutes = null,
            canSave = false
        ),
        // Loading state
        EditRecordUiState(
            record = sampleRecord(),
            dateText = "29.04.2026",
            timeValue = TextFieldValue("14:30"),
            validationError = null,
            isLoading = true,
            error = null,
            restOnTime = null,
            restElapsedMinutes = null,
            canSave = false
        )
    )
}

@Preview
@Composable
private fun EditRecordScreenPreview(
    @PreviewParameter(EditRecordStateProvider::class) state: EditRecordUiState
) {
    HLTheme {
        EditRecordContent(
            state = state,
            callbacks = object : EditRecordCallbacks {
                override fun updateDate(date: String) {}
                override fun updateTime(time: TextFieldValue) {}
                override fun updateText(text: String) {}
                override fun adjustDate(days: Int) {}
                override fun adjustTime(minutes: Int) {}
                override fun setTimeToNow() {}
                override fun save() {}
                override fun delete() {}
            },
            onClose = { },
            onHistory = { },
            focusRequester = FocusRequester()
        )
    }
}
