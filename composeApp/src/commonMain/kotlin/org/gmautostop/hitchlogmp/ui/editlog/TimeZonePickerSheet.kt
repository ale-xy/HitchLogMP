package org.gmautostop.hitchlogmp.ui.editlog

import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.close
import hitchlogmp.composeapp.generated.resources.time_zone_clear_search
import hitchlogmp.composeapp.generated.resources.time_zone_hint
import hitchlogmp.composeapp.generated.resources.time_zone_picker_title
import hitchlogmp.composeapp.generated.resources.time_zone_search_placeholder
import kotlinx.coroutines.delay
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLLoadingState
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLShapes
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Instant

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
internal fun TimeZonePickerContent(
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
                style = HLTypography.titleLarge,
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
                style = HLTypography.bodyMedium,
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
            textStyle = HLTypography.bodyLarge.copy(fontWeight = FontWeight.Normal, color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.weight(1f).semantics { contentDescription = placeholder },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(placeholder, style = HLTypography.bodyLarge.copy(fontWeight = FontWeight.Normal), color = MaterialTheme.colorScheme.onSurfaceVariant)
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

@Preview
@Composable
private fun TimeZonePickerContentPreview(
    @PreviewParameter(TimeZonePickerStateProvider::class) picker: TimeZonePickerState
) {
    HLTheme {
        TimeZonePickerContent(
            picker = picker,
            onQueryChange = {},
            onSelect = {},
            onClose = {},
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)
        )
    }
}

@Preview
@Composable
private fun DragHandlePreview() {
    HLTheme {
        DragHandle()
    }
}

@Preview
@Composable
private fun SearchFieldPreview(@PreviewParameter(TimeZoneQueryProvider::class) query: String) {
    HLTheme {
        SearchField(query = query, onQueryChange = {})
    }
}
