package org.gmautostop.hitchlogmp.ui.editlog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.time_zone_change
import hitchlogmp.composeapp.generated.resources.time_zone_device
import hitchlogmp.composeapp.generated.resources.time_zone_hint
import hitchlogmp.composeapp.generated.resources.time_zone_label
import hitchlogmp.composeapp.generated.resources.time_zone_moscow
import hitchlogmp.composeapp.generated.resources.time_zone_moscow_device
import hitchlogmp.composeapp.generated.resources.time_zone_no_results
import hitchlogmp.composeapp.generated.resources.time_zone_picker_title
import hitchlogmp.composeapp.generated.resources.time_zone_search
import hitchlogmp.composeapp.generated.resources.time_zone_search_placeholder
import hitchlogmp.composeapp.generated.resources.time_zone_selected
import kotlinx.datetime.UtcOffset
import org.gmautostop.hitchlogmp.domain.logic.MOSCOW_TIME_ZONE_ID
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLBottomSheet
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLLoadingState
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLSpacing
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneOption
import org.jetbrains.compose.resources.stringResource

// ── Time Zone Row ────────────────────────────────────────────────────────────

/**
 * Shows the chronicle's time zone ("Москва, UTC+03:00"); a tap opens the picker.
 */
@Composable
fun TimeZoneRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tintColor = MaterialTheme.colorScheme.onSurfaceVariant
    val title = stringResource(Res.string.time_zone_label)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(
                onClickLabel = stringResource(Res.string.time_zone_change),
                role = Role.Button,
                onClick = onClick
            )
            .padding(start = 20.dp, top = 14.dp, end = 20.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Public,
            contentDescription = title,
            tint = tintColor,
            modifier = Modifier
                .size(24.dp)
                .padding(top = 2.dp)
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = TextStyle(fontSize = 14.sp, color = tintColor)
            )
            Text(
                text = label,
                style = HLTypography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

// ── Time Zone Picker ─────────────────────────────────────────────────────────

/**
 * Bottom sheet with quick choices (device zone, Moscow) and a searchable list of zones.
 * Selecting a zone changes only how the chronicle's times are shown; stored moments stay as they are.
 */
@Composable
fun TimeZonePickerSheet(
    picker: TimeZonePickerState?,
    onQueryChange: (String) -> Unit,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    HLBottomSheet(
        open = picker != null,
        title = stringResource(Res.string.time_zone_picker_title),
        onClose = onDismiss,
        content = {
            if (picker != null) {
                TimeZonePickerContent(
                    picker = picker,
                    onQueryChange = onQueryChange,
                    onSelect = onSelect
                )
            }
        }
    )
}

@Composable
private fun TimeZonePickerContent(
    picker: TimeZonePickerState,
    onQueryChange: (String) -> Unit,
    onSelect: (String?) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HLSpacing.xl)
            .padding(bottom = HLSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(HLSpacing.md)
    ) {
        Text(
            text = stringResource(Res.string.time_zone_hint),
            style = HLTypography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        QuickChoices(picker = picker, onSelect = onSelect)

        OutlinedTextField(
            value = picker.query,
            onValueChange = onQueryChange,
            singleLine = true,
            placeholder = { Text(stringResource(Res.string.time_zone_search_placeholder)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = stringResource(Res.string.time_zone_search)
                )
            },
            modifier = Modifier.fillMaxWidth()
        )

        when {
            picker.isLoading -> HLLoadingState(modifier = Modifier.fillMaxWidth().height(120.dp))
            picker.results.isEmpty() -> Text(
                text = stringResource(Res.string.time_zone_no_results),
                style = HLTypography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = HLSpacing.lg)
            )
            else -> LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                items(picker.results, key = { it.id }) { option ->
                    TimeZoneItem(
                        option = option,
                        isSelected = option.id == picker.selectedId,
                        onClick = { onSelect(option.id) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
                }
            }
        }
    }
}

/**
 * "Пояс устройства (Израиль)" and "Москва"; one "Москва (пояс устройства)" when the device is in Moscow,
 * so two chips are never selected at once.
 */
@Composable
private fun QuickChoices(
    picker: TimeZonePickerState,
    onSelect: (String?) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(HLSpacing.md)) {
        if (picker.isDeviceMoscow) {
            QuickChoiceChip(
                label = stringResource(Res.string.time_zone_moscow_device),
                selected = picker.selectedId == MOSCOW_TIME_ZONE_ID,
                onClick = { onSelect(MOSCOW_TIME_ZONE_ID) }
            )
        } else {
            QuickChoiceChip(
                label = stringResource(Res.string.time_zone_device, picker.deviceName.ifEmpty { picker.deviceId }),
                selected = picker.selectedId == picker.deviceId,
                onClick = { onSelect(null) }
            )
            QuickChoiceChip(
                label = stringResource(Res.string.time_zone_moscow),
                selected = picker.selectedId == MOSCOW_TIME_ZONE_ID,
                onClick = { onSelect(MOSCOW_TIME_ZONE_ID) }
            )
        }
    }
}

@Composable
private fun QuickChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = stringResource(Res.string.time_zone_selected),
                    modifier = Modifier.size(FilterChipDefaults.IconSize)
                )
            }
        } else {
            null
        }
    )
}

/** Name ("Германия"), id below in small type (Europe/Berlin), offset on the right, check if selected. */
@Composable
private fun TimeZoneItem(
    option: TimeZoneOption,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = HLSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HLSpacing.md)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = option.name,
                style = HLTypography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = option.id,
                style = HLTypography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = option.offsetText,
            style = HLTypography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = stringResource(Res.string.time_zone_selected),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        } else {
            // Keep offsets aligned whether or not the row is selected
            Spacer(Modifier.size(20.dp))
        }
    }
}

// ── Previews ─────────────────────────────────────────────────────────────────

private val previewOptions = listOf(
    TimeZoneOption(MOSCOW_TIME_ZONE_ID, "Москва", UtcOffset(hours = 3)),
    TimeZoneOption("Europe/Berlin", "Германия", UtcOffset(hours = 1)),
    TimeZoneOption("Asia/Jerusalem", "Израиль", UtcOffset(hours = 2)),
    TimeZoneOption("America/New_York", "Нью-Йорк", UtcOffset(hours = -5)),
)

@Preview
@Composable
private fun TimeZoneRowPreview() {
    HLTheme {
        TimeZoneRow(label = "Москва, UTC+03:00", onClick = {})
    }
}

@Preview
@Composable
private fun TimeZonePickerContentPreview() {
    HLTheme {
        TimeZonePickerContent(
            picker = TimeZonePickerState(
                results = previewOptions,
                selectedId = MOSCOW_TIME_ZONE_ID,
                deviceId = "Asia/Jerusalem",
                deviceName = "Израиль",
                isLoading = false
            ),
            onQueryChange = {},
            onSelect = {}
        )
    }
}

@Preview
@Composable
private fun TimeZonePickerDeviceInMoscowPreview() {
    HLTheme {
        TimeZonePickerContent(
            picker = TimeZonePickerState(
                results = previewOptions,
                selectedId = MOSCOW_TIME_ZONE_ID,
                deviceId = MOSCOW_TIME_ZONE_ID,
                deviceName = "Москва",
                isLoading = false
            ),
            onQueryChange = {},
            onSelect = {}
        )
    }
}
