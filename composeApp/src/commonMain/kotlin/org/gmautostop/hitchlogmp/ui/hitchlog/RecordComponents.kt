package org.gmautostop.hitchlogmp.ui.hitchlog

import org.gmautostop.hitchlogmp.domain.model.selectionText

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.possible_duplicate
import hitchlogmp.composeapp.generated.resources.race_finish_can_edit
import hitchlogmp.composeapp.generated.resources.race_record_locked
import kotlinx.datetime.LocalDate
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.formatDateLocale
import org.gmautostop.hitchlogmp.timeFormatForDisplay
import org.gmautostop.hitchlogmp.ui.components.toStringResource
import org.gmautostop.hitchlogmp.ui.components.toUi
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLCard
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLIconBadge
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLSectionHeader
import org.gmautostop.hitchlogmp.ui.designsystem.components.IconBadgeSize
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.RecordColor
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.recordChipColors
import org.gmautostop.hitchlogmp.ui.races.ChronicleAuthor
import org.gmautostop.hitchlogmp.ui.recordedit.markSummaryText
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import hitchlogmp.composeapp.generated.resources.race_checkpoint_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun DateHeader(date: LocalDate) {
    HLSectionHeader(text = formatDateLocale(date).uppercase())
}

@Composable
fun RecordGroupCard(
    items: List<HitchLogRecord>,
    chronicleLocked: Boolean = false,
    chroniclesPublished: Boolean = false,
    checkpointsById: Map<String, Checkpoint> = emptyMap(),
    markCrewNumbers: Map<String, String> = emptyMap(),
    editRecord: (String) -> Unit,
    recordAuthors: Map<String, ChronicleAuthor> = emptyMap(),
    possibleDuplicates: Map<String, HitchLogRecord> = emptyMap(),
    onPossibleDuplicate: (String) -> Unit = {},
) {
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
    ) {
        items.forEachIndexed { idx, record ->
            val isPossibleDuplicate = record.id in possibleDuplicates
            RecordItem(
                record = record,
                isLast = idx == items.lastIndex,
                locked = chroniclesPublished || (chronicleLocked && record.type != HitchLogRecordType.FINISH),
                editableFinish = chronicleLocked && !chroniclesPublished && record.type == HitchLogRecordType.FINISH,
                checkpoint = if (record.type == HitchLogRecordType.CHECKPOINT) {
                    record.checkpointId?.let(checkpointsById::get)
                } else null,
                markCrewNumbers = markCrewNumbers,
                onClick = { if (isPossibleDuplicate) onPossibleDuplicate(record.id) else editRecord(record.id) },
                author = record.authorUid?.let(recordAuthors::get),
                isPossibleDuplicate = isPossibleDuplicate,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecordItem(
    record: HitchLogRecord,
    isLast: Boolean,
    locked: Boolean = false,
    editableFinish: Boolean = false,
    checkpoint: Checkpoint? = null,
    markCrewNumbers: Map<String, String> = emptyMap(),
    onClick: (() -> Unit)?,
    author: ChronicleAuthor? = null,
    isPossibleDuplicate: Boolean = false,
) {
    val recordTypeUi = record.type.toUi()
    val chipColors = recordChipColors(recordTypeUi.color, recordTypeUi.end)
    val checkpointCode = record.checkpointCode ?: checkpoint?.code
    val label = if (record.type == HitchLogRecordType.CHECKPOINT && checkpointCode != null) {
        stringResource(Res.string.race_checkpoint_title, checkpointCode)
    } else stringResource(record.type.toStringResource())
    val duplicateColors = recordChipColors(RecordColor.YELLOW, end = false)
    val duplicateHighlight = if (isPossibleDuplicate) {
        Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
            .drawWithContent {
                drawContent()
                drawRect(duplicateColors.bg, size = Size(4.dp.toPx(), size.height))
            }
    } else Modifier

    Column(
        Modifier
            .fillMaxWidth()
            .then(duplicateHighlight)
            .then(if (onClick == null) Modifier else Modifier.clickable(enabled = !locked || isPossibleDuplicate, onClick = onClick))
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = if (author == null && !isPossibleDuplicate) Alignment.CenterVertically else Alignment.Top,
        ) {
            HLIconBadge(
                icon = recordTypeUi.icon,
                chipColors = chipColors,
                size = IconBadgeSize.LARGE
            )

            Column(Modifier.weight(1f)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = label,
                        style = HLTypography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (isPossibleDuplicate) {
                        Row(
                            Modifier.background(duplicateColors.bg, RoundedCornerShape(11.dp))
                                .heightIn(min = 22.dp)
                                .padding(start = 6.dp, end = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.ContentCopy, null, Modifier.size(14.dp), tint = duplicateColors.fg)
                            Text(stringResource(Res.string.possible_duplicate), color = duplicateColors.fg,
                                style = HLTypography.labelMedium)
                        }
                    }
                    if (editableFinish) {
                        Row(
                            Modifier.clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = null,
                                modifier = Modifier.height(14.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                stringResource(Res.string.race_finish_can_edit),
                                style = HLTypography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
                val description = when (record.type) {
                    HitchLogRecordType.MEET -> record.selectionText
                    HitchLogRecordType.FINISH -> record.selectionText
                    HitchLogRecordType.CHECKPOINT -> record.checkpointDescription.orEmpty()
                    else -> ""
                }.takeIf(String::isNotBlank)
                if (description != null && description.trim() != record.text.trim()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = description,
                        style = HLTypography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (record.type == HitchLogRecordType.FINISH || record.type == HitchLogRecordType.CHECKPOINT) record.marks.forEach { mark ->
                    val summary = markSummaryText(mark, mark.participantId?.let(markCrewNumbers::get))
                    if (summary.isNotBlank()) {
                        Text(
                            summary,
                            modifier = Modifier.padding(top = 4.dp),
                            style = HLTypography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (record.text.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = record.text,
                        style = HLTypography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (editableFinish) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = timeFormatForDisplay.format(record.time),
                    style = HLTypography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                author?.let { ChronicleAuthorAvatar(it, size = 24.dp, fontSize = 11.sp) }
                if (locked) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = stringResource(Res.string.race_record_locked),
                        modifier = Modifier.height(16.dp),
                        tint = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }

        if (!isLast) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                thickness = 1.dp,
            )
        }
    }
}

// ── Previews ─────────────────────────────────────────────────────────────────

@Preview
@Composable
private fun DateHeaderPreview() {
    HLTheme {
        Column(Modifier.background(MaterialTheme.colorScheme.background)) {
            DateHeader(date = LocalDate(2026, 4, 28))
        }
    }
}

@Preview
@Composable
private fun RecordItemVariantsPreview() {
    HLTheme {
        Column(
            Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp)
        ) {
            HLCard {
                RecordItem(
                    record = sampleRecord(
                        type = HitchLogRecordType.START,
                        text = "Старт от метро Сокол"
                    ),
                    isLast = false,
                    onClick = { }
                )
                RecordItem(
                    record = sampleRecord(
                        type = HitchLogRecordType.LIFT,
                        text = "Газель, водитель Владимир",
                        offsetMinutes = 15
                    ),
                    isLast = false,
                    onClick = { }
                )
                RecordItem(
                    record = sampleRecord(
                        type = HitchLogRecordType.CHECKPOINT,
                        text = "КП1 - Владимир, получена отметка",
                        offsetMinutes = 180
                    ),
                    isLast = false,
                    onClick = { }
                )
                RecordItem(
                    record = sampleRecord(
                        type = HitchLogRecordType.GET_OFF,
                        text = "",
                        offsetMinutes = 185
                    ),
                    isLast = false,
                    onClick = { }
                )
                RecordItem(
                    record = sampleRecord(
                        type = HitchLogRecordType.REST_ON,
                        text = "Отдых у заправки",
                        offsetMinutes = 425
                    ),
                    isLast = true,
                    onClick = { }
                )
            }
        }
    }
}

@Preview
@Composable
private fun RecordGroupCardPreview() {
    HLTheme {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            RecordGroupCard(
                items = listOf(
                    sampleRecord(
                        id = "r1",
                        type = HitchLogRecordType.START,
                        text = "Старт от метро Сокол",
                        offsetMinutes = 0
                    ),
                    sampleRecord(
                        id = "r2",
                        type = HitchLogRecordType.LIFT,
                        text = "Газель, Владимир",
                        offsetMinutes = 15
                    ),
                    sampleRecord(
                        id = "r3",
                        type = HitchLogRecordType.CHECKPOINT,
                        text = "КП1 - Владимир",
                        offsetMinutes = 180
                    ),
                    sampleRecord(
                        id = "r4",
                        type = HitchLogRecordType.GET_OFF,
                        text = "Трасса М7",
                        offsetMinutes = 185
                    )
                ),
                editRecord = { }
            )
        }
    }
}
