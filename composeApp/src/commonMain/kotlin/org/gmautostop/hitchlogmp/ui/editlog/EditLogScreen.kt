package org.gmautostop.hitchlogmp.ui.editlog

import androidx.compose.material.icons.outlined.Lock
import androidx.compose.ui.unit.sp
import hitchlogmp.composeapp.generated.resources.race_chronicle_team_locked
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.cancel
import hitchlogmp.composeapp.generated.resources.chronicle_name_label
import hitchlogmp.composeapp.generated.resources.color_label
import hitchlogmp.composeapp.generated.resources.comment_label
import hitchlogmp.composeapp.generated.resources.comment_placeholder
import hitchlogmp.composeapp.generated.resources.delete_chronicle_message
import hitchlogmp.composeapp.generated.resources.delete_chronicle_title
import hitchlogmp.composeapp.generated.resources.delete_confirm
import hitchlogmp.composeapp.generated.resources.edit_chronicle_title
import hitchlogmp.composeapp.generated.resources.new_chronicle
import hitchlogmp.composeapp.generated.resources.save
import hitchlogmp.composeapp.generated.resources.team_label
import hitchlogmp.composeapp.generated.resources.race_chronicle_edit_race
import hitchlogmp.composeapp.generated.resources.race_chronicle_zone_moscow
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.LogColor
import org.gmautostop.hitchlogmp.ui.Error
import org.gmautostop.hitchlogmp.ui.ObserveAsEvents
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLConfirmationDialog
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLLoadingState
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLTopBar
import org.gmautostop.hitchlogmp.ui.designsystem.components.LabeledFieldRow
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.needsOutline
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.resolve
import org.jetbrains.compose.resources.stringResource

@Composable
fun EditLogScreen(
    viewModel: EditLogViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToLog: (String) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is EditLogEvent.NavigateBack -> onNavigateBack()
            is EditLogEvent.NavigateToLog -> onNavigateToLog(event.logId)
        }
    }

    EditLogScreen(
        state = state,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack
    )
}

@Composable
fun EditLogScreen(
    state: EditLogState,
    onAction: (EditLogAction) -> Unit,
    onNavigateBack: () -> Unit
) {
    when {
        state.isLoading -> HLLoadingState()
        state.error != null -> Error(state.error.displayMessage)
        state.log != null -> EditLogContent(
            log = state.log,
            isNewMode = state.isNewMode,
            isSaveEnabled = state.isSaveEnabled,
            showDeleteDialog = state.showDeleteDialog,
            timeZoneLabel = state.timeZoneLabel,
            isDeviceTimeZone = state.isDeviceTimeZone,
            isRaceChronicle = state.isRaceChronicle,
            raceName = state.raceName,
            raceCrewLabel = state.raceCrewLabel,
            timeZonePicker = state.timeZonePicker,
            onAction = onAction,
            onNavigateBack = onNavigateBack
        )
    }
}

@Composable
private fun EditLogContent(
    log: HitchLog,
    isNewMode: Boolean,
    isSaveEnabled: Boolean,
    showDeleteDialog: Boolean,
    timeZoneLabel: String,
    isDeviceTimeZone: Boolean,
    isRaceChronicle: Boolean,
    raceName: String?,
    raceCrewLabel: String?,
    timeZonePicker: TimeZonePickerState?,
    onAction: (EditLogAction) -> Unit,
    onNavigateBack: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    var nameFocused by remember { mutableStateOf(false) }
    var teamFocused by remember { mutableStateOf(false) }
    var commentFocused by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxSize()) {
            // Top Bar
            HLTopBar(
                title = stringResource(if (isNewMode) Res.string.new_chronicle else Res.string.edit_chronicle_title),
                onNavigateUp = onNavigateBack,
                navigationIcon = Icons.Default.Close,
                actions = {
                    if (!isNewMode) {
                        IconButton(onClick = { onAction(EditLogAction.OnShowDeleteDialog) }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(Res.string.delete_confirm),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )

            // Name field row
            LabeledFieldRow(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                label = stringResource(Res.string.chronicle_name_label),
                value = log.name,
                onValueChange = { onAction(EditLogAction.OnNameChange(it)) },
                singleLine = false,
                isFocused = nameFocused,
                fieldModifier = Modifier
                    .focusRequester(focusRequester)
                    .onFocusChanged { nameFocused = it.isFocused }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)

            if (isRaceChronicle) {
                LockedTeamRow(raceCrewLabel)
            } else {
                LabeledFieldRow(
                    icon = Icons.Default.Group,
                    label = stringResource(Res.string.team_label),
                    value = log.team ?: "",
                    onValueChange = { onAction(EditLogAction.OnTeamChange(it)) },
                    singleLine = true,
                    isFocused = teamFocused,
                    fieldModifier = Modifier.onFocusChanged { teamFocused = it.isFocused }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)

            // Color picker row
            ColorPickerRow(
                selectedColor = log.color,
                onColorSelected = { onAction(EditLogAction.OnColorChange(it)) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)

            if (isRaceChronicle) {
                RaceChronicleSettingsRow(raceName.orEmpty())
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
            }

            // Time zone row — opens the picker
            TimeZoneRow(
                label = if (isRaceChronicle) stringResource(Res.string.race_chronicle_zone_moscow) else timeZoneLabel,
                isDeviceZone = isDeviceTimeZone,
                isActive = timeZonePicker != null,
                onClick = { if (!isRaceChronicle) onAction(EditLogAction.OnTimeZoneClick) },
                isLocked = isRaceChronicle,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)

            // Comment field row — takes remaining space
            LabeledFieldRow(
                icon = Icons.Default.Chat,
                label = stringResource(Res.string.comment_label),
                value = log.comment ?: "",
                onValueChange = { onAction(EditLogAction.OnCommentChange(it)) },
                singleLine = false,
                isFocused = commentFocused,
                placeholder = stringResource(Res.string.comment_placeholder),
                modifier = Modifier.weight(1f),
                fieldModifier = Modifier.onFocusChanged { commentFocused = it.isFocused }
            )

            // Save Button
            Box(Modifier.padding(16.dp)) {
                Button(
                    onClick = { onAction(EditLogAction.OnSaveClick) },
                    enabled = isSaveEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Text(
                        text = stringResource(Res.string.save),
                        style = HLTypography.labelLarge.copy(
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
        }

        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }

        // Delete Dialog
        HLConfirmationDialog(
            visible = showDeleteDialog,
            onDismiss = { onAction(EditLogAction.OnDismissDeleteDialog) },
            title = stringResource(Res.string.delete_chronicle_title),
            message = stringResource(Res.string.delete_chronicle_message, log.name),
            confirmLabel = stringResource(Res.string.delete_confirm),
            cancelLabel = stringResource(Res.string.cancel),
            onConfirm = { onAction(EditLogAction.OnDeleteClick) },
            icon = Icons.Default.Delete,
            isDestructive = true
        )

        TimeZonePickerSheet(
            picker = timeZonePicker,
            onQueryChange = { onAction(EditLogAction.OnTimeZoneQueryChange(it)) },
            onSelect = { onAction(EditLogAction.OnTimeZoneSelected(it)) },
            onDismiss = { onAction(EditLogAction.OnDismissTimeZonePicker) }
        )
    }
}

@Composable
private fun LockedTeamRow(crewLabel: String?) {
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Group, contentDescription = null, tint = variant, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.team_label), style = TextStyle(fontSize = 14.sp, color = variant))
            Text(
                crewLabel ?: "—",
                modifier = Modifier.padding(top = 4.dp),
                style = TextStyle(fontSize = 18.sp, lineHeight = 25.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Outlined.Lock,
                contentDescription = stringResource(Res.string.race_chronicle_team_locked),
                tint = variant,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun RaceChronicleSettingsRow(name: String) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
            .padding(start = 20.dp, top = 14.dp, end = 20.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Default.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp).padding(top = 2.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.race_chronicle_edit_race),
                style = TextStyle(fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant),
            )
            Text(
                name,
                modifier = Modifier.padding(top = 4.dp),
                style = TextStyle(fontSize = 18.sp, lineHeight = 25.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ColorPickerRow(
    selectedColor: LogColor,
    onColorSelected: (LogColor) -> Unit,
    modifier: Modifier = Modifier
) {
    val tintColor = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 20.dp, top = 14.dp, end = 20.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Palette,
            contentDescription = null,
            tint = tintColor,
            modifier = Modifier
                .size(24.dp)
                .padding(top = 2.dp)
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.color_label),
                style = TextStyle(fontSize = 14.sp, color = tintColor)
            )

            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LogColor.entries.forEach { entry ->
                    ColorSwatch(
                        color = entry,
                        isSelected = entry == selectedColor,
                        onClick = { onColorSelected(entry) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSwatch(
    color: LogColor,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val resolvedColor = color.resolve()
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val onSurface = MaterialTheme.colorScheme.onSurface

    // Check tint: dark for YELLOW and WHITE, white otherwise
    val checkTint = when (color) {
        LogColor.YELLOW, LogColor.WHITE -> onSurface
        else -> Color.White
    }

    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(resolvedColor)
            .then(
                when {
                    isSelected -> Modifier.border(1.dp, onSurface, CircleShape)
                    color.needsOutline -> Modifier.border(0.5.dp, outlineVariant, CircleShape)
                    else -> Modifier
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = checkTint,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

private class EditLogStatePreviewProvider : PreviewParameterProvider<EditLogState> {
    override val values: Sequence<EditLogState> = sequenceOf(
        EditLogState(
            log = null,
            isLoading = true,
            error = null,
            showDeleteDialog = false,
            isNewMode = true,
            isSaveEnabled = false
        ),
        EditLogState(
            log = HitchLog(id = "", userId = "user1", name = ""),
            isLoading = false,
            error = null,
            showDeleteDialog = false,
            isNewMode = true,
            isSaveEnabled = false
        ),
        EditLogState(
            log = HitchLog(
                id = "log1",
                userId = "user1",
                name = "Москва → Санкт-Петербург",
                team = "Иванов + Сидорова",
                comment = "Тренировочная гонка",
                timeZone = "Europe/Moscow"
            ),
            isLoading = false,
            error = null,
            showDeleteDialog = false,
            isNewMode = false,
            isSaveEnabled = true,
            timeZoneLabel = "Москва, UTC+03:00"
        ),
        EditLogState(
            log = HitchLog(id = "log1", userId = "user1", name = "Москва → Санкт-Петербург"),
            isLoading = false,
            error = null,
            showDeleteDialog = true,
            isNewMode = false,
            isSaveEnabled = true
        ),
        EditLogState(
            log = HitchLog(id = "log1", userId = "user1", name = "Москва → Санкт-Петербург"),
            isLoading = false,
            error = AppError.NetworkError("Ошибка сохранения"),
            showDeleteDialog = false,
            isNewMode = false,
            isSaveEnabled = true
        )
    )
}

@Preview
@Composable
private fun EditLogScreenPreview(
    @PreviewParameter(EditLogStatePreviewProvider::class) state: EditLogState
) {
    HLTheme {
        EditLogScreen(
            state = state,
            onAction = {},
            onNavigateBack = {}
        )
    }
}
