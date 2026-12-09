package org.gmautostop.hitchlogmp.ui.editlog

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.close
import hitchlogmp.composeapp.generated.resources.time_zone_as_device
import hitchlogmp.composeapp.generated.resources.time_zone_clear_search
import hitchlogmp.composeapp.generated.resources.time_zone_device
import hitchlogmp.composeapp.generated.resources.time_zone_found
import hitchlogmp.composeapp.generated.resources.time_zone_hint
import hitchlogmp.composeapp.generated.resources.time_zone_item_description
import hitchlogmp.composeapp.generated.resources.time_zone_label
import hitchlogmp.composeapp.generated.resources.time_zone_moscow
import hitchlogmp.composeapp.generated.resources.time_zone_no_results
import hitchlogmp.composeapp.generated.resources.time_zone_picker_title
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
import hitchlogmp.composeapp.generated.resources.time_zone_row_description
import hitchlogmp.composeapp.generated.resources.time_zone_search_placeholder
import hitchlogmp.composeapp.generated.resources.time_zone_selected_description
import kotlinx.coroutines.delay
import kotlinx.datetime.UtcOffset
import org.gmautostop.hitchlogmp.domain.logic.MOSCOW_TIME_ZONE_ID
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLLoadingState
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLShapes
import org.gmautostop.hitchlogmp.ui.timezone.QuickChoice
import org.gmautostop.hitchlogmp.ui.timezone.QuickChoiceKind
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneGroup
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneMatch
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneOption
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneRegion
import org.gmautostop.hitchlogmp.ui.timezone.formatZoneClock
import org.gmautostop.hitchlogmp.ui.timezone.groupTimeZoneOptions
import org.gmautostop.hitchlogmp.ui.timezone.quickChoices
import org.gmautostop.hitchlogmp.ui.timezone.searchTimeZones
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Instant

// ── Text styles of the design (sp / line height) ─────────────────────────────

@Composable
private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tabular: Boolean = false): TextStyle =
    MaterialTheme.typography.bodyMedium.copy(
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        letterSpacing = TextUnit.Unspecified,
        fontFeatureSettings = if (tabular) "tnum" else null,
    )

@Composable
private fun sectionHeaderStyle(): TextStyle =
    style(12, 16, FontWeight.Medium).copy(letterSpacing = 0.5.sp)

// ── A. Time zone row ─────────────────────────────────────────────────────────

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
    modifier: Modifier = Modifier
) {
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    val description = stringResource(Res.string.time_zone_row_description, label)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (isActive) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick(); true }
            }
            .clickable(onClick = onClick)
            .padding(start = 16.dp, top = 14.dp, end = 8.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Schedule,
            contentDescription = null,
            tint = variant,
            modifier = Modifier.padding(top = 2.dp).size(20.dp)
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(Res.string.time_zone_label), style = style(12, 16), color = variant)
            Text(label, style = style(15, 22), color = MaterialTheme.colorScheme.onSurface)
            if (isDeviceZone) {
                DeviceLine(stringResource(Res.string.time_zone_as_device))
            }
        }
        Box(Modifier.size(40.dp).align(Alignment.CenterVertically), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = variant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/** Phone icon + text, 13 sp: "как на устройстве", device place in the quick choice. */
@Composable
private fun DeviceLine(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            imageVector = Icons.Outlined.Smartphone,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Text(text, style = style(13, 18), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ── B. Picker sheet ──────────────────────────────────────────────────────────

/**
 * Full-height sheet: quick choices and all zones by region, or search results.
 * A tap on a zone selects it and closes the sheet; close, swipe down and scrim close it without changes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeZonePickerSheet(
    picker: TimeZonePickerState?,
    onQueryChange: (String) -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (picker == null) return

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // Full height, but the sheet's top stays below the status bar
        modifier = Modifier.statusBarsPadding(),
        shape = HLShapes.bottomSheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        scrimColor = Color.Black.copy(alpha = 0.32f),
        dragHandle = { DragHandle() }
    ) {
        TimeZonePickerContent(
            picker = picker,
            onQueryChange = onQueryChange,
            onSelect = onSelect,
            onClose = onDismiss,
            modifier = Modifier.fillMaxHeight()
        )
    }
}

@Composable
private fun DragHandle() {
    Box(
        Modifier
            .padding(top = 12.dp, bottom = 4.dp)
            .size(width = 32.dp, height = 4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

/** Wall clock that ticks at the start of every minute while the picker is shown. */
@Composable
private fun rememberMinuteClock(start: Instant): State<Instant> =
    produceState(initialValue = start) {
        while (true) {
            val millis = Clock.System.now().toEpochMilliseconds()
            delay(60_000 - millis % 60_000)
            value = Clock.System.now()
        }
    }

@Composable
private fun TimeZonePickerContent(
    picker: TimeZonePickerState,
    onQueryChange: (String) -> Unit,
    onSelect: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clock = rememberMinuteClock(picker.openedAt)

    Column(modifier.fillMaxWidth()) {
        // Header
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(start = 24.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(Res.string.time_zone_picker_title),
                style = style(20, 28, FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(Res.string.close),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Hint
        Row(
            Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(Res.string.time_zone_hint),
                style = style(13, 18),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        SearchField(
            query = picker.query,
            onQueryChange = onQueryChange,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
        )

        if (picker.isLoading) {
            HLLoadingState(modifier = Modifier.fillMaxWidth().height(160.dp))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f).imePadding().selectableGroup(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                if (picker.query.isBlank()) {
                    quickChoiceSection(picker, clock, onSelect)
                    regionGroups(picker, clock, onSelect)
                } else if (picker.results.isEmpty()) {
                    item(key = "empty") { EmptyResults(onClear = { onQueryChange("") }) }
                } else {
                    searchResults(picker, clock, onSelect)
                }
            }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val placeholder = stringResource(Res.string.time_zone_search_placeholder)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = style(16, 24).copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.weight(1f).semantics { contentDescription = placeholder },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(placeholder, style = style(16, 24), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    inner()
                }
            }
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(Res.string.time_zone_clear_search),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

// ── Sections ─────────────────────────────────────────────────────────────────

private fun LazyListScope.quickChoiceSection(
    picker: TimeZonePickerState,
    clock: State<Instant>,
    onSelect: (String) -> Unit
) {
    if (picker.quickChoices.isEmpty()) return
    item(key = "quick") {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) {
            Text(
                text = stringResource(Res.string.time_zone_quick_choice).uppercase(),
                style = sectionHeaderStyle(),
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
        Text(title, style = style(16, 22, FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface)
        if (withPhone) {
            DeviceLine(subtitle)
        } else {
            Text(subtitle, style = style(13, 18), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.regionGroups(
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
private fun LazyListScope.searchResults(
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
        style = sectionHeaderStyle(),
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

// ── Rows ─────────────────────────────────────────────────────────────────────

/** Place (up to 2 lines) and IANA id in monospace, matched fragments highlighted. */
@Composable
private fun ZoneListRow(
    match: TimeZoneMatch,
    selected: Boolean,
    clock: State<Instant>,
    onClick: () -> Unit
) {
    val option = match.option
    val highlight = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    val offsetHighlight = if (match.offsetMatch) OFFSET_SIGN_START until option.offsetText.length else null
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
        offsetText = highlighted(option.offsetText, offsetHighlight, highlight),
        clock = clock,
    ) {
        Text(
            text = highlighted(option.name, match.nameMatch, highlight),
            style = style(16, 22, FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = highlighted(option.id, match.idMatch, highlight),
            style = style(12, 16).copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** In "UTC+03:00" the sign and digits are highlighted, not "UTC". */
private const val OFFSET_SIGN_START = 3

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
private fun ZoneRadioRow(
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
                style = style(14, 20, FontWeight.Medium, tabular = true),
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
        style = style(12, 16, tabular = true),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun EmptyResults(onClear: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Outlined.SearchOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(48.dp)
        )
        Text(
            text = stringResource(Res.string.time_zone_no_results),
            style = style(16, 24, FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 16.dp)
        )
        OutlinedButton(
            onClick = onClear,
            modifier = Modifier.padding(top = 24.dp).height(44.dp),
            shape = RoundedCornerShape(22.dp),
            contentPadding = PaddingValues(horizontal = 20.dp),
            border = ButtonDefaults.outlinedButtonBorder(enabled = true).copy(
                brush = SolidColor(MaterialTheme.colorScheme.outline)
            )
        ) {
            Text(
                text = stringResource(Res.string.time_zone_clear_search),
                style = style(14, 20, FontWeight.Medium),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

// ── Previews ─────────────────────────────────────────────────────────────────

private val previewNow = Instant.parse("2026-01-15T06:32:00Z")

private fun previewOption(id: String, name: String, hours: Int, minutes: Int = 0) =
    TimeZoneOption(id, name, UtcOffset(hours = hours, minutes = minutes))

private val previewOptions = listOf(
    previewOption(MOSCOW_TIME_ZONE_ID, "Москва", 3),
    previewOption("Europe/Berlin", "Германия", 1),
    previewOption("Asia/Yekaterinburg", "Екатеринбург", 5),
    previewOption("Asia/Jerusalem", "Израиль", 2),
    previewOption("Asia/Kamchatka", "Петропавловск-Камчатский", 12),
    previewOption("Atlantic/Bermuda", "Бермудские Острова", -4),
    previewOption("America/New_York", "Нью-Йорк", -5),
)

private fun previewPicker(selectedId: String, deviceId: String, query: String = "") = TimeZonePickerState(
    query = query,
    selectedId = selectedId,
    deviceId = deviceId,
    openedAt = previewNow,
    quickChoices = quickChoices(
        selected = previewOptions.first { it.id == selectedId },
        device = previewOptions.first { it.id == deviceId },
        moscow = previewOptions.first(),
    ),
    groups = groupTimeZoneOptions(previewOptions),
    results = searchTimeZones(previewOptions, query),
    isLoading = false,
)

@Preview
@Composable
private fun TimeZoneRowPreview() {
    HLTheme {
        Column {
            TimeZoneRow(label = "Екатеринбург, UTC+05:00", isDeviceZone = true, isActive = false, onClick = {})
            TimeZoneRow(label = "Москва, UTC+03:00", isDeviceZone = false, isActive = true, onClick = {})
        }
    }
}

@Preview
@Composable
private fun TimeZonePickerDevicePreview() {
    HLTheme {
        TimeZonePickerContent(previewPicker("Asia/Yekaterinburg", "Asia/Yekaterinburg"), {}, {}, {})
    }
}

@Preview
@Composable
private fun TimeZonePickerDeviceMoscowPreview() {
    HLTheme {
        TimeZonePickerContent(previewPicker(MOSCOW_TIME_ZONE_ID, MOSCOW_TIME_ZONE_ID), {}, {}, {})
    }
}

@Preview
@Composable
private fun TimeZonePickerRarePreview() {
    HLTheme(darkTheme = true) {
        TimeZonePickerContent(previewPicker("Asia/Jerusalem", "Asia/Yekaterinburg"), {}, {}, {})
    }
}

@Preview
@Composable
private fun TimeZonePickerSearchPreview() {
    HLTheme {
        TimeZonePickerContent(previewPicker(MOSCOW_TIME_ZONE_ID, "Asia/Yekaterinburg", query = "бер"), {}, {}, {})
    }
}

@Preview
@Composable
private fun TimeZonePickerEmptyPreview() {
    HLTheme {
        TimeZonePickerContent(previewPicker(MOSCOW_TIME_ZONE_ID, "Asia/Yekaterinburg", query = "Зеленоград"), {}, {}, {})
    }
}
