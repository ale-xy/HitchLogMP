package org.gmautostop.hitchlogmp.ui.recordedit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.race_checkpoint_title
import hitchlogmp.composeapp.generated.resources.record_checkpoint_floating
import hitchlogmp.composeapp.generated.resources.record_checkpoint_sheet_title
import hitchlogmp.composeapp.generated.resources.record_checkpoints_available_now
import hitchlogmp.composeapp.generated.resources.record_checkpoints_later
import hitchlogmp.composeapp.generated.resources.record_choose_checkpoint
import org.gmautostop.hitchlogmp.domain.logic.groupInfo
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLBottomSheet
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CheckpointField(checkpoint: Checkpoint?, onClick: (() -> Unit)?) {
    RaceRecordField(
        leading = {
            if (checkpoint == null) {
                Icon(Icons.Default.LocationOn, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                CheckpointCodeBadge(checkpoint)
            }
        },
        trailing = Icons.Default.ChevronRight,
        onClick = onClick,
    ) {
        Text(
            if (checkpoint == null) stringResource(Res.string.record_choose_checkpoint)
            else stringResource(Res.string.race_checkpoint_title, checkpoint.code),
            style = MaterialTheme.typography.bodyLarge,
            fontSize = 18.sp,
            color = if (checkpoint == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        if (checkpoint != null && checkpoint.description.isNotBlank()) {
            Text(
                checkpoint.description,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun CheckpointShortcuts(checkpoints: List<Checkpoint>, onSelect: (String) -> Unit) {
    if (checkpoints.isEmpty()) return
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .horizontalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        checkpoints.forEach { checkpoint ->
            val floating = checkpoint.groupInfo().isFloating
            Box(
                Modifier.height(40.dp).clip(CircleShape)
                    .then(
                        if (floating) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        else Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                    )
                    .clickable(role = Role.Button) { onSelect(checkpoint.id) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(Res.string.race_checkpoint_title, checkpoint.code),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (floating) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun CheckpointPickerSheet(
    checkpoints: List<Checkpoint>,
    suggested: List<Checkpoint>,
    selectedId: String?,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val suggestedIds = suggested.map(Checkpoint::id).toSet()
    val later = checkpoints.filterNot { it.id in suggestedIds }
    val availableTitle = stringResource(Res.string.record_checkpoints_available_now)
    val laterTitle = stringResource(Res.string.record_checkpoints_later)
    HLBottomSheet(
        open = true,
        title = stringResource(Res.string.record_checkpoint_sheet_title),
        onClose = onDismiss,
        content = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 430.dp).padding(bottom = 12.dp)) {
                if (suggested.isNotEmpty()) {
                    item { CheckpointSectionLabel(availableTitle) }
                    items(suggested, key = { it.id }) { checkpoint ->
                        CheckpointOption(checkpoint, selectedId == checkpoint.id, later = false) { onSelect(checkpoint.id) }
                    }
                }
                if (later.isNotEmpty()) {
                    item { CheckpointSectionLabel(laterTitle) }
                    items(later, key = { it.id }) { checkpoint ->
                        CheckpointOption(checkpoint, selectedId == checkpoint.id, later = true) { onSelect(checkpoint.id) }
                    }
                }
            }
        },
    )
}

@Composable
private fun CheckpointSectionLabel(text: String) {
    Text(
        text.uppercase(),
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun CheckpointOption(checkpoint: Checkpoint, selected: Boolean, later: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckpointCodeBadge(checkpoint, later)
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.race_checkpoint_title, checkpoint.code),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (later) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            val description = if (checkpoint.groupInfo().isFloating) {
                listOf(checkpoint.description, stringResource(Res.string.record_checkpoint_floating))
                    .filter(String::isNotBlank).joinToString(" · ")
            } else {
                checkpoint.description
            }
            if (description.isNotBlank()) {
                Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(
            if (selected) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CheckpointCodeBadge(checkpoint: Checkpoint, muted: Boolean = false) {
    val floating = checkpoint.groupInfo().isFloating
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.widthIn(min = 40.dp).height(40.dp).clip(CircleShape)
            .then(
                if (floating) Modifier.border(1.dp, colors.outline, CircleShape)
                else Modifier.background(if (muted) colors.surfaceContainerHigh else colors.primaryContainer)
            )
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            checkpoint.code,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = when {
                floating -> colors.primary
                muted -> colors.onSurfaceVariant
                else -> colors.onPrimaryContainer
            },
        )
    }
}
