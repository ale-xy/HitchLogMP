package org.gmautostop.hitchlogmp.ui.editlog

import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLSpacing
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.time_zone_as_device
import hitchlogmp.composeapp.generated.resources.time_zone_label
import hitchlogmp.composeapp.generated.resources.time_zone_row_description
import hitchlogmp.composeapp.generated.resources.race_chronicle_zone_accessibility
import hitchlogmp.composeapp.generated.resources.race_chronicle_zone_locked
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The chronicle's zone on the edit screen ("Екатеринбург, UTC+05:00"); a tap opens the picker.
 *
 * @param label Place and offset
 * @param isDeviceZone Adds "как на устройстве"
 * @param isActive The picker is open: the row is highlighted
 */
@Composable
fun TimeZoneRow(
    label: String,
    isDeviceZone: Boolean,
    isActive: Boolean,
    onClick: () -> Unit,
    isLocked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    val description = if (isLocked) stringResource(Res.string.race_chronicle_zone_accessibility) else stringResource(Res.string.time_zone_row_description, label)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (isActive) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface)
            .then(if (isLocked) Modifier.semantics { contentDescription = description } else Modifier.clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick(); true }
            })
            .then(if (isLocked) Modifier else Modifier.clickable(onClick = onClick))
            // Same start padding, icon box and text column as the neighbouring rows of the edit screen
            .padding(start = 20.dp, top = 14.dp, end = 8.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Schedule,
            contentDescription = null,
            tint = variant,
            modifier = Modifier.size(24.dp).padding(top = 2.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.time_zone_label), style = TextStyle(fontSize = 14.sp, color = variant))
            // Same gap between label and value as the neighbouring text field rows
            Text(
                label,
                style = TextStyle(fontSize = 18.sp, lineHeight = 25.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = HLSpacing.xs)
            )
            if (isLocked) {
                Text(stringResource(Res.string.race_chronicle_zone_locked), style = HLTypography.bodyMedium, color = variant, modifier = Modifier.padding(top = HLSpacing.sm))
            } else if (isDeviceZone) {
                Box(Modifier.padding(top = HLSpacing.sm)) {
                    DeviceLine(stringResource(Res.string.time_zone_as_device))
                }
            }
        }
        Box(Modifier.size(40.dp).align(Alignment.CenterVertically), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isLocked) Icons.Outlined.Lock else Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = variant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/** Phone icon + text, 13 sp: "как на устройстве", device place in the quick choice. */
@Composable
internal fun DeviceLine(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            imageVector = Icons.Outlined.Smartphone,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Text(text, style = HLTypography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Preview
@Composable
private fun TimeZoneRowPreview(@PreviewParameter(TimeZoneRowStateProvider::class) state: TimeZoneRowPreviewState) {
    HLTheme {
        TimeZoneRow(label = state.label, isDeviceZone = state.isDeviceZone, isActive = state.isActive, onClick = {})
    }
}

@Preview
@Composable
private fun DeviceLinePreview() {
    HLTheme {
        DeviceLine("Пояс устройства")
    }
}

@Preview
@Composable
private fun RaceTimeZoneLockedPreview() {
    HLTheme {
        TimeZoneRow(
            label = "Москва, UTC+03:00",
            isDeviceZone = false,
            isActive = false,
            onClick = {},
            isLocked = true,
        )
    }
}
