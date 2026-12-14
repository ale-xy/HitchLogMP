package org.gmautostop.hitchlogmp.ui.races

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.race_chronicle_create_new
import hitchlogmp.composeapp.generated.resources.race_chronicle_create_title
import hitchlogmp.composeapp.generated.resources.race_chronicle_link_existing
import hitchlogmp.composeapp.generated.resources.race_chronicle_waiting
import hitchlogmp.composeapp.generated.resources.race_chronicle_link
import hitchlogmp.composeapp.generated.resources.race_chronicle_title
import hitchlogmp.composeapp.generated.resources.race_chronicle_time_note
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLBottomSheet
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.tooling.preview.Preview

@Composable
internal fun RaceChronicleLinkSheet(
    visible: Boolean,
    raceTitle: String,
    logs: List<LinkableChronicleUi>,
    selectedLogId: String?,
    isLoading: Boolean,
    onClose: () -> Unit,
    onCreate: () -> Unit,
    onSelect: (String) -> Unit,
    onAttach: () -> Unit,
) {
    HLBottomSheet(
        open = visible,
        title = stringResource(Res.string.race_chronicle_title),
        onClose = { if (!isLoading) onClose() },
        content = {
        Column(Modifier.fillMaxWidth().height(520.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(Res.string.race_chronicle_time_note), style = HLTypography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable(enabled = !isLoading, onClick = onCreate)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.race_chronicle_create_new), style = HLTypography.titleMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(stringResource(Res.string.race_chronicle_create_title, raceTitle), style = HLTypography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .85f))
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(stringResource(Res.string.race_chronicle_link_existing), style = HLTypography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(logs, key = { it.id }) { log ->
                        val selected = selectedLogId == log.id
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
                                .clickable(enabled = !isLoading) { onSelect(log.id) }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Default.AutoStories, contentDescription = null, modifier = Modifier.padding(9.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(log.name, style = HLTypography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                log.subtitle?.let { Text(it, style = HLTypography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (isLoading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 8.dp))
                    Text(
                        stringResource(Res.string.race_chronicle_waiting),
                        style = HLTypography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                Button(
                    onClick = onAttach,
                    enabled = selectedLogId != null && !isLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(),
                ) {
                    Text(stringResource(if (isLoading) Res.string.race_chronicle_waiting else Res.string.race_chronicle_link), style = HLTypography.labelLarge)
                }
            }
        }
        }
    )
}

@Preview
@Composable
private fun RaceChronicleLinkSheetPreview() {
    HLTheme {
        RaceChronicleLinkSheet(
            visible = true,
            raceTitle = "Санкт-Петербург — Казань",
            logs = listOf(
                LinkableChronicleUi("1", "Москва → Санкт-Петербург", "12.05.2026"),
                LinkableChronicleUi("2", "Поездка в Казань", "19.05.2026"),
            ),
            selectedLogId = "1",
            isLoading = false,
            onClose = {},
            onCreate = {},
            onSelect = {},
            onAttach = {},
        )
    }
}
