package org.gmautostop.hitchlogmp.ui.recordedit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import hitchlogmp.composeapp.generated.resources.*
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.gmautostop.hitchlogmp.dateFormat
import org.gmautostop.hitchlogmp.domain.model.CheckpointMark
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.parseFlexibleTime
import org.gmautostop.hitchlogmp.timeFormat
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLSaveBar
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLTopBar
import org.jetbrains.compose.resources.stringResource

private data class MarkDraft(
    val participantId: String?,
    val rawNumber: String?,
    val date: LocalDate?,
    val timeText: String,
    val restText: String,
    val partsText: String,
) {
    constructor(mark: CheckpointMark) : this(
        mark.participantId,
        mark.rawNumber,
        mark.date,
        mark.time?.let(timeFormat::format).orEmpty(),
        mark.restUsed?.asMarkRest().orEmpty(),
        mark.restParts?.toString().orEmpty(),
    )

    private val time get() = parseFlexibleTime(timeText)
    private val restMinutes get() = parseMarkRest(restText)
    private val restParts get() = partsText.toIntOrNull()?.takeIf { it >= 0 }
    val timeInvalid get() = timeText.isNotBlank() && time == null
    val restInvalid get() = restText.isNotBlank() && restMinutes == null
    val partsInvalid get() = partsText.isNotBlank() && restParts == null
    val valid get() = !timeInvalid && !restInvalid && !partsInvalid

    fun toMark(): CheckpointMark = CheckpointMark(
        participantId = participantId,
        rawNumber = rawNumber,
        date = date,
        time = time,
        restUsed = restMinutes,
        restParts = restParts,
    )
}

private fun parseMarkRest(value: String): Int? {
    val parts = value.trim().split(':')
    if (parts.size != 2) return null
    val hours = parts[0].toLongOrNull()?.takeIf { it in 0..(Int.MAX_VALUE / 60) } ?: return null
    val minutes = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    return (hours * 60 + minutes).takeIf { it <= Int.MAX_VALUE }?.toInt()
}

@Composable
internal fun CheckpointMarksEditor(
    title: String,
    initialMarks: List<CheckpointMark>,
    participants: List<PublicParticipant>,
    ownParticipantId: String?,
    today: LocalDate,
    onClose: () -> Unit,
    onDone: (List<CheckpointMark>) -> Unit,
) {
    var drafts by remember { mutableStateOf(initialMarks.map(::MarkDraft)) }
    var pickerIndex by remember { mutableStateOf<Int?>(null) }
    var dateIndex by remember { mutableStateOf<Int?>(null) }
    val available = remember(participants, ownParticipantId) {
        participants.filter { it.id != ownParticipantId && it.raceNumber != null }.sortedBy { it.raceNumber }
    }
    val canFinish = drafts.all { it.valid }
    val done = { onDone(drafts.map(MarkDraft::toMark).filter { it != CheckpointMark() }) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .systemBarsPadding().imePadding(),
        ) {
            HLTopBar(title, onNavigateUp = onClose, barHeight = 64.dp, actions = {
                TextButton(onClick = done, enabled = canFinish) {
                    Text(stringResource(Res.string.record_done))
                }
            })
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                drafts.forEachIndexed { index, draft ->
                    fun update(value: MarkDraft) {
                        drafts = drafts.mapIndexed { position, old -> if (position == index) value else old }
                    }

                    MarkDraftCard(
                        index = index,
                        draft = draft,
                        participants = available,
                        chosenIds = drafts.mapNotNull(MarkDraft::participantId).toSet(),
                        today = today,
                        choosingParticipant = pickerIndex == index,
                        choosingDate = dateIndex == index,
                        onParticipantMenu = { pickerIndex = if (it) index else null },
                        onDateMenu = { dateIndex = if (it) index else null },
                        onChange = ::update,
                        onDelete = {
                            pickerIndex = null
                            dateIndex = null
                            drafts = drafts.filterIndexed { position, _ -> position != index }
                        },
                    )
                }
                AddMarkButton { drafts += MarkDraft(CheckpointMark()) }
            }
            HLSaveBar(stringResource(Res.string.record_done), enabled = canFinish, onClick = done)
        }
    }
}

@Composable
private fun AddMarkButton(onClick: () -> Unit) {
    val outline = MaterialTheme.colorScheme.outlineVariant
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .drawBehind {
                val inset = 0.75.dp.toPx()
                drawRoundRect(
                    color = outline,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - 2 * inset, size.height - 2 * inset),
                    cornerRadius = CornerRadius(12.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))),
                )
            }
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(Res.string.record_add_mark), color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun MarkDraftCard(
    index: Int,
    draft: MarkDraft,
    participants: List<PublicParticipant>,
    chosenIds: Set<String>,
    today: LocalDate,
    choosingParticipant: Boolean,
    choosingDate: Boolean,
    onParticipantMenu: (Boolean) -> Unit,
    onDateMenu: (Boolean) -> Unit,
    onChange: (MarkDraft) -> Unit,
    onDelete: () -> Unit,
) {
    val crewNumber = participants.firstOrNull { it.id == draft.participantId }?.raceNumber?.toString()
        ?: draft.rawNumber
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface),
    ) {
        Box {
            Row(
                Modifier.fillMaxWidth().height(52.dp).padding(start = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text((index + 1).toString(), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelSmall)
                }
                Text(
                    crewNumber?.let { stringResource(Res.string.record_crew_number, it) }
                        ?: stringResource(Res.string.record_choose_participant),
                    Modifier.weight(1f).clickable { onParticipantMenu(true) }.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, stringResource(Res.string.delete), tint = MaterialTheme.colorScheme.error)
                }
            }
            MarkParticipantMenu(
                expanded = choosingParticipant,
                participants = participants,
                chosenIds = chosenIds,
                onDismiss = { onParticipantMenu(false) },
                onSelect = { id, raw ->
                    onChange(draft.copy(participantId = id, rawNumber = raw))
                    onParticipantMenu(false)
                },
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerLow)
        Row(Modifier.fillMaxWidth().height(56.dp)) {
            Box(Modifier.weight(1f)) {
                Row(
                    Modifier.fillMaxSize().clickable { onDateMenu(true) }.padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.DateRange, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column {
                        Text(
                            stringResource(Res.string.record_mark_date),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            draft.date?.let(dateFormat::format) ?: stringResource(Res.string.record_mark_date_hint),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
                DropdownMenu(expanded = choosingDate, onDismissRequest = { onDateMenu(false) }) {
                    listOf(today, today.minus(1, DateTimeUnit.DAY)).forEach { date ->
                        DropdownMenuItem(
                            text = { Text(dateFormat.format(date)) },
                            onClick = {
                                onChange(draft.copy(date = date))
                                onDateMenu(false)
                            },
                        )
                    }
                }
            }
            MarkFieldDivider()
            MarkTextField(
                draft.timeText, { onChange(draft.copy(timeText = it)) },
                stringResource(Res.string.record_mark_time), stringResource(Res.string.record_mark_time_hint),
                Icons.Default.Schedule, draft.timeInvalid, Modifier.weight(1f),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerLow)
        Row(Modifier.fillMaxWidth().height(56.dp)) {
            MarkTextField(
                draft.restText, { onChange(draft.copy(restText = it)) },
                stringResource(Res.string.record_mark_rest), stringResource(Res.string.record_mark_rest_hint),
                Icons.Default.Hotel, draft.restInvalid, Modifier.weight(1f),
            )
            MarkFieldDivider()
            MarkTextField(
                draft.partsText, { onChange(draft.copy(partsText = it)) },
                stringResource(Res.string.record_mark_parts), "—",
                null, draft.partsInvalid, Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MarkTextField(
    text: String,
    onChange: (String) -> Unit,
    label: String,
    hint: String,
    icon: ImageVector?,
    invalid: Boolean,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxHeight().padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = if (invalid) colors.error else colors.onSurfaceVariant)
            BasicTextField(
                value = text,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = if (invalid) colors.error else colors.onSurface),
                keyboardOptions = KeyboardOptions(keyboardType = if (icon == null) KeyboardType.Number else KeyboardType.Text),
                cursorBrush = SolidColor(colors.primary),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth()) {
                        if (text.isEmpty()) Text(
                            hint,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.outline,
                        )
                        inner()
                    }
                },
            )
        }
    }
}

@Composable
private fun MarkFieldDivider() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceContainerLow))
}

@Composable
private fun MarkParticipantMenu(
    expanded: Boolean,
    participants: List<PublicParticipant>,
    chosenIds: Set<String>,
    onDismiss: () -> Unit,
    onSelect: (participantId: String?, rawNumber: String?) -> Unit,
) {
    var manualNumber by remember(expanded) { mutableStateOf("") }
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 12.dp)) {
            participants.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { crew ->
                        val alreadyChosen = crew.id in chosenIds
                        FilterChip(
                            selected = alreadyChosen,
                            onClick = { onSelect(crew.id, null) },
                            label = { Text(stringResource(Res.string.record_crew_number, crew.raceNumber.toString())) },
                            leadingIcon = if (alreadyChosen) ({
                                Icon(Icons.Default.Check, null, Modifier.size(14.dp))
                            }) else null,
                        )
                    }
                }
            }
            OutlinedTextField(
                value = manualNumber,
                onValueChange = { manualNumber = it },
                placeholder = { Text(stringResource(Res.string.record_manual_number_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
            )
            TextButton(
                onClick = { onSelect(null, manualNumber.trim()) },
                enabled = manualNumber.isNotBlank(),
            ) { Text(stringResource(Res.string.record_done)) }
        }
    }
}
