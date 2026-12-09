package org.gmautostop.hitchlogmp.ui.editlog

import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.time_zone_item_description
import hitchlogmp.composeapp.generated.resources.time_zone_selected_description
import kotlinx.datetime.UtcOffset
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneMatch
import org.gmautostop.hitchlogmp.ui.timezone.formatZoneClock
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** Place (up to 2 lines) and IANA id in monospace, matched fragments highlighted. */
@Composable
internal fun ZoneListRow(
    match: TimeZoneMatch,
    selected: Boolean,
    clock: State<Instant>,
    onClick: () -> Unit
) {
    val option = match.option
    val highlight = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    val description = stringResource(
        Res.string.time_zone_item_description,
        option.name, option.id, option.offsetText, formatZoneClock(option.offset, clock.value)
    ).let { if (selected) stringResource(Res.string.time_zone_selected_description, it) else it }

    ZoneRadioRow(
        selected = selected,
        description = description,
        onClick = onClick,
        horizontalPadding = 24.dp,
        offset = option.offset,
        offsetText = highlighted(option.offsetText, match.offsetMatch, highlight),
        clock = clock,
    ) {
        Text(
            text = highlighted(option.name, match.nameMatch, highlight),
            style = HLTypography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = highlighted(option.id, match.idMatch, highlight),
            style = HLTypography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun highlighted(text: String, range: IntRange?, style: SpanStyle): AnnotatedString =
    if (range == null || range.isEmpty() || range.last >= text.length) {
        AnnotatedString(text)
    } else {
        buildAnnotatedString {
            append(text.substring(0, range.first))
            withStyle(style) { append(text.substring(range.first, range.last + 1)) }
            append(text.substring(range.last + 1))
        }
    }

/**
 * Radio row: radio, text column, offset and current time on the right. The whole row is the target;
 * for accessibility it is one radio button with [description].
 */
@Composable
internal fun ZoneRadioRow(
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    horizontalPadding: Dp,
    offset: UtcOffset,
    offsetText: AnnotatedString,
    clock: State<Instant>,
    text: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .background(if (selected) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.RadioButton
                this.selected = selected
                onClick { onClick(); true }
            }
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = MaterialTheme.colorScheme.primary,
                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            text()
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = offsetText,
                style = HLTypography.bodyMedium.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface
            )
            ZoneClock(offset, clock)
        }
    }
}

/** Reads the clock here, so a minute tick recomposes only the times, not the rows. */
@Composable
private fun ZoneClock(offset: UtcOffset, clock: State<Instant>) {
    Text(
        text = formatZoneClock(offset, clock.value),
        style = HLTypography.bodySmall.copy(fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Preview
@Composable
private fun ZoneListRowPreview(@PreviewParameter(ZoneMatchProvider::class) state: ZoneMatchPreviewState) {
    HLTheme {
        ZoneListRow(state.match, state.selected, previewClock, onClick = {})
    }
}

@Preview
@Composable
private fun ZoneRadioRowPreview() {
    HLTheme {
        ZoneRadioRow(
            selected = true,
            description = "",
            onClick = {},
            horizontalPadding = 16.dp,
            offset = UtcOffset(hours = 3),
            offsetText = AnnotatedString("UTC+03:00"),
            clock = previewClock,
        ) {
            Text("Москва", style = HLTypography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Preview
@Composable
private fun ZoneClockPreview() {
    HLTheme {
        ZoneClock(UtcOffset(hours = -4), previewClock)
    }
}
