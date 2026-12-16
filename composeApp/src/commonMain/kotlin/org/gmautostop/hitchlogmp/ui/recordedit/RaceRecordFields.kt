package org.gmautostop.hitchlogmp.ui.recordedit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.RecordColor
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.recordChipColors
import hitchlogmp.composeapp.generated.resources.*
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format
import kotlinx.datetime.format.byUnicodePattern
import org.gmautostop.hitchlogmp.domain.model.CheckpointMark
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.timeFormat
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLBottomSheet
import org.jetbrains.compose.resources.stringResource

private val compactMarkDate = LocalDate.Format { byUnicodePattern("dd.MM") }

internal fun PublicParticipant.personNames(): List<String> =
    (listOf(leaderName) + followerNames).filter(String::isNotBlank)

@Composable
internal fun FinishClosureNotice() {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Lock, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        Text(
            stringResource(Res.string.record_finish_closure_notice),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
internal fun FinishLegendRow(checkpoint: Checkpoint) {
    val colors = recordChipColors(RecordColor.BLUE, end = false)
    RaceRecordField(
        leading = {
            Box(
                Modifier.widthIn(min = 40.dp).heightIn(min = 40.dp).clip(CircleShape)
                    .background(colors.bg).padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(checkpoint.code, color = colors.fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        },
        trailing = Icons.Default.Lock,
    ) {
        Text(
            stringResource(Res.string.finish),
            style = MaterialTheme.typography.bodyLarge,
            fontSize = 18.sp,
        )
        if (checkpoint.description.isNotBlank()) Text(
            checkpoint.description,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun MeetingField(crew: PublicParticipant?, rawNumber: String?, onClick: (() -> Unit)?) {
    val number = crew?.raceNumber?.toString() ?: rawNumber
    RaceRecordField(
        leading = {
            if (number == null) {
                Icon(Icons.Default.Group, null, tint = MaterialTheme.colorScheme.primary)
            } else {
                CrewNumberBadge(number)
            }
        },
        trailing = Icons.Default.ChevronRight.takeIf { onClick != null },
        onClick = onClick,
    ) {
        if (crew == null && rawNumber == null) Text(
            stringResource(Res.string.record_choose_participant),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        crew?.personNames()?.forEachIndexed { index, name ->
            Text(
                name,
                style = if (index == 0) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                color = if (index == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun MarksSummaryField(marks: List<CheckpointMark>, participants: List<PublicParticipant>, onClick: (() -> Unit)?) {
    RaceRecordField(
        leading = { Icon(Icons.AutoMirrored.Filled.List, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailing = Icons.Default.ChevronRight.takeIf { onClick != null },
        onClick = onClick,
    ) {
        Text(
            stringResource(Res.string.record_marks).uppercase(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (marks.isEmpty()) {
            Text(stringResource(Res.string.record_marks_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        marks.forEach { mark ->
            val number = participants.firstOrNull { it.id == mark.participantId }?.raceNumber?.toString() ?: mark.rawNumber
            val details = markSummaryText(mark, number)
            if (details.isNotEmpty()) {
                Text(
                    details,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun markSummaryText(mark: CheckpointMark, crewNumber: String?): String = listOfNotNull(
    (crewNumber ?: mark.rawNumber)?.let { stringResource(Res.string.record_crew_number, it) },
    listOfNotNull(mark.date?.format(compactMarkDate), mark.time?.format(timeFormat)).joinToString(" ")
        .takeIf(String::isNotEmpty),
    markRestSummary(mark),
).joinToString(" · ")

@Composable
internal fun markRestSummary(mark: CheckpointMark): String? {
    val duration = mark.restUsed?.asMarkRest()
    val value = mark.restParts?.let { "${duration ?: "—"}/$it" } ?: duration ?: return null
    return stringResource(Res.string.record_mark_rest_summary, value)
}

@Composable
internal fun RaceRecordField(
    leading: @Composable () -> Unit,
    trailing: ImageVector?,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        Row(
            Modifier.fillMaxWidth().then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
                .heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.widthIn(min = 24.dp), contentAlignment = Alignment.Center) { leading() }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
            if (trailing != null) Icon(trailing, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
internal fun MeetingParticipantSheet(
    participants: List<PublicParticipant>,
    isOwnCrewNumber: (String) -> Boolean,
    onDismiss: () -> Unit,
    onSelect: (participantId: String?, rawNumber: String?) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var manualNumber by remember { mutableStateOf("") }
    val visibleCrews = remember(participants, query) {
        val filter = query.trim().removePrefix("№").trim()
        participants.filter { crew ->
            filter.isEmpty() || crew.raceNumber?.toString()?.contains(filter) == true ||
                crew.personNames().joinToString(" ").contains(filter, ignoreCase = true)
        }.sortedBy { it.raceNumber ?: Int.MAX_VALUE }
    }
    HLBottomSheet(
        open = true,
        title = stringResource(Res.string.record_meet_sheet_title),
        onClose = onDismiss,
        content = {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(Res.string.record_search_participant)) },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                )
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 322.dp)) {
                    items(visibleCrews, key = { it.id }) { crew ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onSelect(crew.id, null) }
                                .heightIn(min = 64.dp).padding(horizontal = 4.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            crew.raceNumber?.let {
                                CrewNumberBadge(it.toString())
                            }
                            Column { crew.personNames().forEach { Text(it) } }
                        }
                    }
                }
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 16.dp).clip(shape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.EditNote, contentDescription = null, Modifier.size(22.dp))
                        Text(stringResource(Res.string.record_participant_not_listed), style = MaterialTheme.typography.titleSmall)
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = manualNumber,
                            onValueChange = { manualNumber = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(stringResource(Res.string.record_manual_number_hint)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                        )
                        Button(
                            onClick = { onSelect(null, manualNumber.trim()) },
                            enabled = manualNumber.isNotBlank() && !isOwnCrewNumber(manualNumber),
                        ) { Text(stringResource(Res.string.record_done)) }
                    }
                }
            }
        },
    )
}

@Composable
private fun CrewNumberBadge(number: String) {
    Box(
        Modifier.heightIn(min = 32.dp).widthIn(min = 40.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(Res.string.record_crew_number, number),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

internal fun Int.asMarkRest(): String = "${this / 60}:${(this % 60).toString().padStart(2, '0')}"
