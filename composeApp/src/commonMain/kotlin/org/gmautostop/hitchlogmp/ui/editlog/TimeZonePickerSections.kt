package org.gmautostop.hitchlogmp.ui.editlog

import org.gmautostop.hitchlogmp.ui.designsystem.components.HLEmptyState
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.time_zone_clear_search
import hitchlogmp.composeapp.generated.resources.time_zone_device
import hitchlogmp.composeapp.generated.resources.time_zone_found
import hitchlogmp.composeapp.generated.resources.time_zone_moscow
import hitchlogmp.composeapp.generated.resources.time_zone_no_results
import hitchlogmp.composeapp.generated.resources.time_zone_quick_choice
import hitchlogmp.composeapp.generated.resources.time_zone_quick_description
import hitchlogmp.composeapp.generated.resources.time_zone_region_africa
import hitchlogmp.composeapp.generated.resources.time_zone_region_america
import hitchlogmp.composeapp.generated.resources.time_zone_region_antarctica
import hitchlogmp.composeapp.generated.resources.time_zone_region_arctic
import hitchlogmp.composeapp.generated.resources.time_zone_region_asia
import hitchlogmp.composeapp.generated.resources.time_zone_region_atlantic
import hitchlogmp.composeapp.generated.resources.time_zone_region_australia
import hitchlogmp.composeapp.generated.resources.time_zone_region_europe
import hitchlogmp.composeapp.generated.resources.time_zone_region_indian
import hitchlogmp.composeapp.generated.resources.time_zone_region_pacific
import hitchlogmp.composeapp.generated.resources.time_zone_selected_description
import org.gmautostop.hitchlogmp.domain.logic.MOSCOW_TIME_ZONE_ID
import org.gmautostop.hitchlogmp.ui.timezone.QuickChoice
import org.gmautostop.hitchlogmp.ui.timezone.QuickChoiceKind
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneMatch
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneRegion
import org.gmautostop.hitchlogmp.ui.timezone.quickChoices
import org.jetbrains.compose.resources.StringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

internal fun LazyListScope.quickChoiceSection(
    picker: TimeZonePickerState,
    clock: State<Instant>,
    onSelect: (String) -> Unit
) {
    if (picker.quickChoices.isEmpty()) return
    item(key = "quick") {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) {
            Text(
                text = stringResource(Res.string.time_zone_quick_choice).uppercase(),
                style = HLTypography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp)
            )
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            ) {
                picker.quickChoices.forEachIndexed { index, choice ->
                    if (index > 0) HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    QuickChoiceRow(choice, picker.selectedId == choice.option.id, clock) { onSelect(choice.option.id) }
                }
            }
        }
    }
}

@Composable
private fun QuickChoiceRow(
    choice: QuickChoice,
    selected: Boolean,
    clock: State<Instant>,
    onClick: () -> Unit
) {
    val option = choice.option
    val moscow = stringResource(Res.string.time_zone_moscow)
    val device = stringResource(Res.string.time_zone_device)
    val (title, subtitle) = when (choice.kind) {
        QuickChoiceKind.SELECTED -> option.name to option.id
        QuickChoiceKind.DEVICE -> device to option.name
        QuickChoiceKind.MOSCOW -> moscow to MOSCOW_TIME_ZONE_ID
        QuickChoiceKind.MOSCOW_DEVICE -> moscow to device
    }
    val withPhone = choice.kind == QuickChoiceKind.DEVICE || choice.kind == QuickChoiceKind.MOSCOW_DEVICE
    val description = stringResource(Res.string.time_zone_quick_description, title, subtitle, option.offsetText)
        .let { if (selected) stringResource(Res.string.time_zone_selected_description, it) else it }

    ZoneRadioRow(
        selected = selected,
        description = description,
        onClick = onClick,
        horizontalPadding = 16.dp,
        offset = option.offset,
        offsetText = AnnotatedString(option.offsetText),
        clock = clock,
    ) {
        Text(title, style = HLTypography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        if (withPhone) {
            DeviceLine(subtitle)
        } else {
            Text(subtitle, style = HLTypography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.regionGroups(
    picker: TimeZonePickerState,
    clock: State<Instant>,
    onSelect: (String) -> Unit
) {
    picker.groups.forEach { group ->
        stickyHeader(key = "region-${group.region}") {
            SectionHeader(stringResource(group.region.title))
        }
        items(group.options, key = { "zone-${it.id}" }) { option ->
            ZoneListRow(TimeZoneMatch(option), option.id == picker.selectedId, clock) { onSelect(option.id) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.searchResults(
    picker: TimeZonePickerState,
    clock: State<Instant>,
    onSelect: (String) -> Unit
) {
    stickyHeader(key = "found") {
        SectionHeader(stringResource(Res.string.time_zone_found, picker.results.size))
    }
    items(picker.results, key = { "found-${it.option.id}" }) { match ->
        ZoneListRow(match, match.option.id == picker.selectedId, clock) { onSelect(match.option.id) }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text.uppercase(),
        style = HLTypography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 6.dp)
    )
}

private val TimeZoneRegion.title: StringResource
    get() = when (this) {
        TimeZoneRegion.EUROPE -> Res.string.time_zone_region_europe
        TimeZoneRegion.ASIA -> Res.string.time_zone_region_asia
        TimeZoneRegion.AFRICA -> Res.string.time_zone_region_africa
        TimeZoneRegion.AMERICA -> Res.string.time_zone_region_america
        TimeZoneRegion.ATLANTIC -> Res.string.time_zone_region_atlantic
        TimeZoneRegion.AUSTRALIA -> Res.string.time_zone_region_australia
        TimeZoneRegion.PACIFIC -> Res.string.time_zone_region_pacific
        TimeZoneRegion.INDIAN -> Res.string.time_zone_region_indian
        TimeZoneRegion.ANTARCTICA -> Res.string.time_zone_region_antarctica
        TimeZoneRegion.ARCTIC -> Res.string.time_zone_region_arctic
    }

@Composable
internal fun EmptyResults(onClear: () -> Unit) {
    HLEmptyState(
        icon = Icons.Outlined.SearchOff,
        message = stringResource(Res.string.time_zone_no_results),
        secondaryAction = stringResource(Res.string.time_zone_clear_search) to onClear,
    )
}

@Preview
@Composable
private fun QuickChoiceRowPreview(@PreviewParameter(QuickChoiceProvider::class) state: QuickChoicePreviewState) {
    HLTheme {
        QuickChoiceRow(state.choice, state.selected, previewClock, onClick = {})
    }
}

@Preview
@Composable
private fun SectionHeaderPreview() {
    HLTheme {
        SectionHeader("Европа")
    }
}

@Preview
@Composable
private fun EmptyResultsPreview() {
    HLTheme {
        EmptyResults(onClear = {})
    }
}
