package org.gmautostop.hitchlogmp.ui.editlog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import hitchlogmp.composeapp.generated.resources.time_zone_no_results
import hitchlogmp.composeapp.generated.resources.time_zone_picker_title
import hitchlogmp.composeapp.generated.resources.time_zone_search
import hitchlogmp.composeapp.generated.resources.time_zone_search_placeholder
import hitchlogmp.composeapp.generated.resources.time_zone_selected
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import org.gmautostop.hitchlogmp.domain.logic.MOSCOW_TIME_ZONE_ID
import org.gmautostop.hitchlogmp.domain.logic.timeZoneOrDevice
import org.gmautostop.hitchlogmp.ui.components.formatTimeZone
import org.gmautostop.hitchlogmp.ui.components.formatUtcOffset
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLBottomSheet
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLSpacing
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

// ── Time Zone Row ────────────────────────────────────────────────────────────

/**
 * Shows the chronicle's time zone; a tap opens the picker.
 *
 * @param timeZoneId Stored zone id (null — device zone, for chronicles created before the field existed)
 */
@Composable
fun TimeZoneRow(
    timeZoneId: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tintColor = MaterialTheme.colorScheme.onSurfaceVariant
    val label = stringResource(Res.string.time_zone_label)
    val display = remember(timeZoneId) { formatTimeZone(timeZoneOrDevice(timeZoneId)) }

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
            contentDescription = label,
            tint = tintColor,
            modifier = Modifier
                .size(24.dp)
                .padding(top = 2.dp)
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = TextStyle(fontSize = 14.sp, color = tintColor)
            )
            Text(
                text = display,
                style = HLTypography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

// ── Time Zone Picker ─────────────────────────────────────────────────────────

/**
 * Bottom sheet with quick choices (device zone, Moscow) and a searchable list of all zones.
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

        Row(horizontalArrangement = Arrangement.spacedBy(HLSpacing.md)) {
            FilterChip(
                selected = picker.selectedId == picker.deviceId,
                onClick = { onSelect(null) },
                label = { Text(stringResource(Res.string.time_zone_device, picker.deviceId)) }
            )
            FilterChip(
                selected = picker.selectedId == MOSCOW_TIME_ZONE_ID,
                onClick = { onSelect(MOSCOW_TIME_ZONE_ID) },
                label = { Text(stringResource(Res.string.time_zone_moscow)) }
            )
        }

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

        if (picker.results.isEmpty()) {
            Text(
                text = stringResource(Res.string.time_zone_no_results),
                style = HLTypography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = HLSpacing.lg)
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                items(picker.results, key = { it }) { id ->
                    TimeZoneItem(
                        id = id,
                        isSelected = id == picker.selectedId,
                        onClick = { onSelect(id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeZoneItem(
    id: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val offset = remember(id) {
        runCatching { formatUtcOffset(TimeZone.of(id).offsetAt(Clock.System.now())) }.getOrDefault("")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = HLSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HLSpacing.md)
    ) {
        Text(
            text = id,
            style = HLTypography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = offset,
            style = HLTypography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = stringResource(Res.string.time_zone_selected),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

// ── Previews ─────────────────────────────────────────────────────────────────

@Preview
@Composable
private fun TimeZoneRowPreview() {
    HLTheme {
        TimeZoneRow(timeZoneId = MOSCOW_TIME_ZONE_ID, onClick = {})
    }
}

@Preview
@Composable
private fun TimeZonePickerContentPreview() {
    HLTheme {
        TimeZonePickerContent(
            picker = TimeZonePickerState(
                query = "Euro",
                results = listOf("Europe/Berlin", "Europe/Moscow", "Europe/Samara"),
                selectedId = MOSCOW_TIME_ZONE_ID,
                deviceId = "Asia/Jerusalem"
            ),
            onQueryChange = {},
            onSelect = {}
        )
    }
}
