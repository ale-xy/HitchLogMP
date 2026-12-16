package org.gmautostop.hitchlogmp.ui.recordedit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.PopupProperties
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
    val crewNumber: String?,
    val dateText: String,
    val timeText: String,
    val restText: String,
    val partsText: String,
) {
    constructor(mark: CheckpointMark) : this(
        mark.participantId,
        mark.rawNumber,
        mark.crewNumber,
        mark.date?.let(dateFormat::format).orEmpty(),
        mark.time?.let(timeFormat::format).orEmpty(),
        mark.restUsed?.asMarkRest()?.padStart(5, '0').orEmpty(),
        mark.restParts?.toString().orEmpty(),
    )

    private val date get() = dateFormat.parseOrNull(formatMarkDate(dateText))
    val dateInvalid get() = dateText.isNotBlank() && date == null
    private val time get() = parseFlexibleTime(timeText)
    private val restMinutes get() = parseFlexibleTime(restText)?.let { it.hour * 60 + it.minute }
    private val restParts get() = partsText.toIntOrNull()?.takeIf { it >= 0 }
    val timeInvalid get() = timeText.isNotBlank() && time == null
    val restInvalid get() = restText.isNotBlank() && restMinutes == null
    val partsInvalid get() = partsText.isNotBlank() && restParts == null
    val valid get() = !dateInvalid && !timeInvalid && !restInvalid && !partsInvalid

    fun toMark(): CheckpointMark = CheckpointMark(
        participantId = participantId,
        rawNumber = rawNumber,
        crewNumber = crewNumber,
        date = date,
        time = time,
        restUsed = restMinutes,
        restParts = restParts,
    )
}

private fun formatMarkDate(text: String): String =
    if (text.all(Char::isDigit)) listOf(text.take(2), text.drop(2).take(2), text.drop(4))
        .filter(String::isNotEmpty).joinToString(".") else text

private val markTimeFormat = markFormat {
    if (it.length == 4 && it.all(Char::isDigit)) it.take(2) + ":" + it.takeLast(2) else it
}

private fun markFormat(format: (String) -> String) = VisualTransformation { input ->
    val formatted = format(input.text)
    if (formatted == input.text) return@VisualTransformation TransformedText(input, OffsetMapping.Identity)
    val positions = formatted.indices.filter { formatted[it].isDigit() }.takeLast(input.length)
    TransformedText(AnnotatedString(formatted), object : OffsetMapping {
        override fun originalToTransformed(offset: Int) = positions.getOrNull(offset) ?: formatted.length
        override fun transformedToOriginal(offset: Int) = positions.count { it < offset }
    })
}

private enum class MarkField { NUMBER, DATE, TIME, REST, PARTS }

private class MarkFocus(count: Int) {
    private val fields = List(count * MarkField.entries.size) { FocusRequester() }

    fun modifier(card: Int, field: MarkField): Modifier {
        val index = card * MarkField.entries.size + field.ordinal
        return Modifier.focusRequester(fields[index]).focusProperties {
            previous = fields.getOrNull(index - 1) ?: FocusRequester.Default
            next = fields.getOrNull(index + 1) ?: FocusRequester.Default
        }
    }
}

private val nextNumber = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)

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
    var drafts by remember { mutableStateOf(initialMarks.ifEmpty { listOf(CheckpointMark()) }.map(::MarkDraft)) }
    var pickerIndex by remember { mutableStateOf<Int?>(null) }
    var dateIndex by remember { mutableStateOf<Int?>(null) }
    val available = remember(participants, ownParticipantId) {
        participants.filter { it.id != ownParticipantId && it.raceNumber != null }.sortedBy { it.raceNumber }
    }
    val focus = remember(drafts.size) { MarkFocus(drafts.size) }
    val canFinish = drafts.all { it.valid }
    val done = { onDone(drafts.map(MarkDraft::toMark).filter { it != CheckpointMark() }) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .systemBarsPadding().imePadding(),
        ) {
            HLTopBar(title, onNavigateUp = onClose, barHeight = 64.dp)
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
                        focus = focus,
                        lastCard = index == drafts.lastIndex,
                        index = index,
                        draft = draft,
                        participants = available,
                        chosenIds = drafts.mapNotNull(MarkDraft::participantId).toSet(),
                        today = today,
                        choosingParticipant = pickerIndex == index,
                        choosingDate = dateIndex == index,
                        onParticipantMenu = {
                            if (it) {
                                dateIndex = null
                                pickerIndex = index
                            } else if (pickerIndex == index) pickerIndex = null
                        },
                        onDateMenu = {
                            if (it) {
                                pickerIndex = null
                                dateIndex = index
                            } else if (dateIndex == index) dateIndex = null
                        },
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
            HLSaveBar(stringResource(Res.string.save), enabled = canFinish, onClick = done)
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
    focus: MarkFocus,
    lastCard: Boolean,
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
    val crewNumber = draft.crewNumber ?: participants.firstOrNull { it.id == draft.participantId }?.raceNumber?.toString()
        ?: draft.rawNumber
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().height(52.dp).padding(start = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Text((index + 1).toString(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
                val colors = MaterialTheme.colorScheme
                val interaction = rememberMenuInteraction(onParticipantMenu)
                BasicTextField(
                    value = crewNumber.orEmpty(),
                    onValueChange = { number ->
                        onChange(draft.copy(participantId = null, rawNumber = number.ifBlank { null }, crewNumber = null))
                    },
                    modifier = Modifier.weight(1f).then(focus.modifier(index, MarkField.NUMBER))
                        .onFocusChanged { onParticipantMenu(it.isFocused) }
                        .padding(vertical = 12.dp),
                    interactionSource = interaction,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.primary),
                    cursorBrush = SolidColor(colors.primary),
                    singleLine = true,
                    keyboardOptions = nextNumber,
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth()) {
                            if (crewNumber.isNullOrEmpty()) {
                                Text(stringResource(Res.string.record_choose_participant), color = colors.primary)
                            }
                            Row {
                                if (!crewNumber.isNullOrEmpty()) {
                                    Text(stringResource(Res.string.record_crew_number, ""), color = colors.primary)
                                }
                                inner()
                            }
                        }
                    },
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, stringResource(Res.string.delete), tint = MaterialTheme.colorScheme.error)
                }
            }
            MarkParticipantMenu(
                expanded = choosingParticipant && participants.isNotEmpty(),
                modifier = Modifier.width(maxWidth),
                participants = participants,
                chosenIds = chosenIds,
                onDismiss = { onParticipantMenu(false) },
                onSelect = { id, raw ->
                    if (id != draft.participantId || raw != draft.rawNumber) {
                        val number = participants.firstOrNull { it.id == id }?.raceNumber?.toString()
                        onChange(draft.copy(participantId = id, rawNumber = raw, crewNumber = number))
                    }
                    onParticipantMenu(false)
                },
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerLow)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardWidth = maxWidth
            Row(Modifier.fillMaxWidth().height(56.dp)) {
                MarkTextField(
                    draft.dateText, { onChange(draft.copy(dateText = it)) },
                    stringResource(Res.string.record_mark_date), stringResource(Res.string.record_mark_date_hint),
                    Icons.Default.DateRange, draft.dateInvalid, Modifier.weight(1f),
                    focusModifier = focus.modifier(index, MarkField.DATE),
                    transformation = markFormat(::formatMarkDate),
                    onDateMenu = onDateMenu,
                )
                MarkFieldDivider()
                MarkTextField(
                    draft.timeText, { onChange(draft.copy(timeText = it)) },
                    stringResource(Res.string.record_mark_time), stringResource(Res.string.record_mark_time_hint),
                    Icons.Default.Schedule, draft.timeInvalid, Modifier.weight(1f),
                    focusModifier = focus.modifier(index, MarkField.TIME),
                    transformation = markTimeFormat,
                )
            }
            DropdownMenu(
                expanded = choosingDate,
                properties = PopupProperties(focusable = false),
                onDismissRequest = { onDateMenu(false) },
                modifier = Modifier.width(cardWidth),
                shape = RoundedCornerShape(8.dp),
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val colors = MaterialTheme.colorScheme
                    listOf(today, today.minus(1, DateTimeUnit.DAY)).forEach { date ->
                        Box(
                            Modifier.weight(1f).height(44.dp).clip(CircleShape)
                                .background(if (date == today) colors.primary else colors.surfaceContainerLow)
                                .clickable {
                                    onChange(draft.copy(dateText = dateFormat.format(date)))
                                    onDateMenu(false)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                dateFormat.format(date),
                                color = if (date == today) colors.onPrimary else colors.primary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerLow)
        Row(Modifier.fillMaxWidth().height(56.dp)) {
            MarkTextField(
                draft.restText, { onChange(draft.copy(restText = it)) },
                stringResource(Res.string.record_mark_rest), stringResource(Res.string.record_mark_time_hint),
                Icons.Default.Hotel, draft.restInvalid, Modifier.weight(1f),
                focusModifier = focus.modifier(index, MarkField.REST),
                transformation = markTimeFormat,
            )
            MarkFieldDivider()
            MarkTextField(
                draft.partsText, { onChange(draft.copy(partsText = it.filter(Char::isDigit))) },
                stringResource(Res.string.record_mark_parts), "—",
                null, draft.partsInvalid, Modifier.width(96.dp),
                focusModifier = focus.modifier(index, MarkField.PARTS),
                keyboard = if (lastCard) nextNumber.copy(imeAction = ImeAction.Done) else nextNumber,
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
    focusModifier: Modifier,
    keyboard: KeyboardOptions = nextNumber,
    transformation: VisualTransformation = VisualTransformation.None,
    onDateMenu: ((Boolean) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        modifier = modifier.fillMaxHeight().then(focusModifier)
            .onFocusChanged { onDateMenu?.invoke(it.isFocused) },
        interactionSource = onDateMenu?.let { rememberMenuInteraction(it) },
        visualTransformation = transformation,
        value = text,
        onValueChange = onChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = if (invalid) colors.error else colors.onSurface),
        keyboardOptions = keyboard,
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxSize().padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                Column(Modifier.weight(1f)) {
                    Text(
                        label.uppercase(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (invalid) colors.error else colors.onSurfaceVariant,
                    )
                    Box(Modifier.fillMaxWidth()) {
                        if (text.isEmpty()) Text(
                            hint,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.outline,
                        )
                        inner()
                    }
                }
            }
        },
    )
}

@Composable
private fun MarkFieldDivider() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceContainerLow))
}

@Composable
private fun rememberMenuInteraction(onMenu: (Boolean) -> Unit): MutableInteractionSource {
    val source = remember { MutableInteractionSource() }
    LaunchedEffect(source) {
        source.interactions.collect { if (it is PressInteraction.Release) onMenu(true) }
    }
    return source
}

@Composable
private fun MarkParticipantMenu(
    expanded: Boolean,
    modifier: Modifier,
    participants: List<PublicParticipant>,
    chosenIds: Set<String>,
    onDismiss: () -> Unit,
    onSelect: (participantId: String?, rawNumber: String?) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = false),
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        containerColor = colors.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            participants.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { crew ->
                        val chosen = crew.id in chosenIds
                        Box(Modifier.weight(1f).height(40.dp).alpha(if (chosen) 0.45f else 1f)) {
                            Box(
                                Modifier.fillMaxSize().clip(CircleShape).background(colors.surfaceContainerLow)
                                    .clickable { onSelect(crew.id, null) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    stringResource(Res.string.record_crew_number, crew.raceNumber.toString()),
                                    color = colors.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (chosen) Icon(
                                Icons.Default.Check, null,
                                Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 1.dp).size(14.dp)
                                    .background(colors.primary, CircleShape).padding(2.dp),
                                tint = colors.onPrimary,
                            )
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
