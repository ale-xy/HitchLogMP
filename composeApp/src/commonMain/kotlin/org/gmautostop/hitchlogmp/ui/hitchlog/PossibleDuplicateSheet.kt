package org.gmautostop.hitchlogmp.ui.hitchlog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.delete_duplicate_record
import hitchlogmp.composeapp.generated.resources.duplicate_record_kept_in_history
import hitchlogmp.composeapp.generated.resources.duplicate_record_type_time
import hitchlogmp.composeapp.generated.resources.keep_both_records
import hitchlogmp.composeapp.generated.resources.possible_duplicate
import hitchlogmp.composeapp.generated.resources.possible_duplicate_lifts
import hitchlogmp.composeapp.generated.resources.possible_duplicate_records
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.timeFormatForDisplay
import org.gmautostop.hitchlogmp.ui.components.toStringResource
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLBottomSheet
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import org.gmautostop.hitchlogmp.ui.races.ChronicleAuthor
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PossibleDuplicateSheet(
    first: HitchLogRecord,
    second: HitchLogRecord,
    authors: Map<String, ChronicleAuthor>,
    canDelete: Boolean,
    onDelete: (HitchLogRecord) -> Unit,
    onKeepBoth: () -> Unit,
    onClose: () -> Unit,
) {
    val firstAuthor = first.authorUid?.let(authors::get) ?: return
    val secondAuthor = second.authorUid?.let(authors::get) ?: return
    HLBottomSheet(
        open = true,
        title = stringResource(Res.string.possible_duplicate),
        onClose = onClose,
        content = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(if (first.type == HitchLogRecordType.LIFT) {
                        Res.string.possible_duplicate_lifts
                    } else Res.string.possible_duplicate_records),
                    modifier = Modifier.padding(horizontal = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = HLTypography.bodyMedium,
                )
                DuplicateCard(first, firstAuthor, canDelete) { onDelete(first) }
                DuplicateCard(second, secondAuthor, canDelete) { onDelete(second) }
                Text(
                    stringResource(Res.string.duplicate_record_kept_in_history),
                    modifier = Modifier.padding(horizontal = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = HLTypography.bodySmall,
                )
                TextButton(onClick = onKeepBoth, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(Res.string.keep_both_records))
                }
            }
        },
    )
}

@Composable
private fun DuplicateCard(
    record: HitchLogRecord,
    author: ChronicleAuthor,
    canDelete: Boolean,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(colors.surface)
            .border(1.dp, colors.outlineVariant, shape).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ChronicleAuthorAvatar(author, size = 32.dp, fontSize = 15.sp)
            Column {
                Text(author.name, style = HLTypography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                val type = stringResource(record.type.toStringResource())
                Text(
                    stringResource(Res.string.duplicate_record_type_time, type, timeFormatForDisplay.format(record.time)),
                    color = colors.onSurfaceVariant,
                    style = HLTypography.bodySmall,
                )
            }
        }
        if (record.text.isNotBlank()) Text(record.text, style = HLTypography.bodyMedium)
        OutlinedButton(
            onClick = onDelete,
            enabled = canDelete,
            border = BorderStroke(1.dp, if (canDelete) colors.error else colors.outlineVariant),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(Res.string.delete_duplicate_record))
            }
        }
    }
}
