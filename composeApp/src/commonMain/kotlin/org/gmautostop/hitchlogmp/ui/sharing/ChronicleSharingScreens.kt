package org.gmautostop.hitchlogmp.ui.sharing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hitchlogmp.composeapp.generated.resources.Res
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.gmautostop.hitchlogmp.formatDateLocale
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.displayText
import org.gmautostop.hitchlogmp.domain.repository.ChronicleShareMode
import org.gmautostop.hitchlogmp.shareText
import org.gmautostop.hitchlogmp.ui.Error
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLEmptyState
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLLoadingState
import org.gmautostop.hitchlogmp.ui.hitchlog.DateHeader
import org.gmautostop.hitchlogmp.ui.hitchlog.RecordItem
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant
import hitchlogmp.composeapp.generated.resources.share_access_title
import hitchlogmp.composeapp.generated.resources.share_find
import hitchlogmp.composeapp.generated.resources.share_lookup_failed
import hitchlogmp.composeapp.generated.resources.share_grant_read
import hitchlogmp.composeapp.generated.resources.share_grant_edit
import hitchlogmp.composeapp.generated.resources.share_editing
import hitchlogmp.composeapp.generated.resources.share_add_by_code
import hitchlogmp.composeapp.generated.resources.share_close
import hitchlogmp.composeapp.generated.resources.share_code_hint
import hitchlogmp.composeapp.generated.resources.share_code_placeholder
import hitchlogmp.composeapp.generated.resources.share_copy
import hitchlogmp.composeapp.generated.resources.share_empty
import hitchlogmp.composeapp.generated.resources.share_failed
import hitchlogmp.composeapp.generated.resources.share_for_you
import hitchlogmp.composeapp.generated.resources.share_link
import hitchlogmp.composeapp.generated.resources.share_link_access
import hitchlogmp.composeapp.generated.resources.share_link_help
import hitchlogmp.composeapp.generated.resources.share_link_title
import hitchlogmp.composeapp.generated.resources.share_load_more
import hitchlogmp.composeapp.generated.resources.share_method_link
import hitchlogmp.composeapp.generated.resources.share_moscow_time
import hitchlogmp.composeapp.generated.resources.share_navigate_back
import hitchlogmp.composeapp.generated.resources.share_only_me
import hitchlogmp.composeapp.generated.resources.share_only_me_personal
import hitchlogmp.composeapp.generated.resources.share_only_me_race
import hitchlogmp.composeapp.generated.resources.share_people
import hitchlogmp.composeapp.generated.resources.share_people_access
import hitchlogmp.composeapp.generated.resources.share_race_finished
import hitchlogmp.composeapp.generated.resources.share_race_locked
import hitchlogmp.composeapp.generated.resources.share_race_number
import hitchlogmp.composeapp.generated.resources.share_remove_viewer
import hitchlogmp.composeapp.generated.resources.share_retry
import hitchlogmp.composeapp.generated.resources.share_send
import hitchlogmp.composeapp.generated.resources.share_tab_available
import hitchlogmp.composeapp.generated.resources.share_tab_mine
import hitchlogmp.composeapp.generated.resources.share_unavailable
import hitchlogmp.composeapp.generated.resources.share_view
import hitchlogmp.composeapp.generated.resources.share_view_description
import hitchlogmp.composeapp.generated.resources.share_view_description_no_name
import hitchlogmp.composeapp.generated.resources.share_viewers

@Composable
internal fun ShareSettingsScreen(viewModel: ShareSettingsViewModel, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings = state.settings
    Column {
        ShareSettingsHeader(settings?.name, settings?.isRace == true && settings.canShare, onClose)
        when {
            settings == null && state.busy -> HLLoadingState()
            settings == null -> Error(stringResource(Res.string.share_failed))
            else -> Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                if (!settings.canShare) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                            .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null)
                        Text(stringResource(Res.string.share_race_locked), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                ShareModeRow(Icons.Default.Lock, stringResource(Res.string.share_only_me),
                    stringResource(if (settings.isRace) Res.string.share_only_me_race else Res.string.share_only_me_personal),
                    settings.mode == ChronicleShareMode.PRIVATE, !state.busy) {
                    viewModel.changeMode(ChronicleShareMode.PRIVATE)
                }
                ShareModeRow(Icons.Default.Group, stringResource(Res.string.share_people),
                    stringResource(Res.string.share_people_access),
                    settings.mode == ChronicleShareMode.USERS, settings.canShare && !state.busy) {
                    viewModel.changeMode(ChronicleShareMode.USERS)
                }
                if (settings.mode == ChronicleShareMode.USERS) ShareViewers(state, viewModel)
                ShareModeRow(Icons.Default.Link, stringResource(Res.string.share_link),
                    stringResource(Res.string.share_link_access),
                    settings.mode == ChronicleShareMode.LINK, settings.canShare && !state.busy) {
                    viewModel.changeMode(ChronicleShareMode.LINK)
                }
                if (settings.mode == ChronicleShareMode.LINK) {
                    settings.linkToken?.let { ShareLinkPanel(viewModel.linkUrl(it), it) }
                }
                if (state.failed) {
                    Text(
                        stringResource(Res.string.share_failed),
                        Modifier.padding(20.dp),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareSettingsHeader(name: String?, raceFinished: Boolean, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).background(MaterialTheme.colorScheme.surface).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.share_close))
        }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(stringResource(Res.string.share_access_title), style = MaterialTheme.typography.titleLarge)
            if (!name.isNullOrBlank()) {
                val subtitle = if (raceFinished) stringResource(Res.string.share_race_finished, name) else name
                Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun ShareModeRow(
    icon: ImageVector, title: String, description: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val textColor = if (enabled || selected) colors.onSurface else colors.onSurface.copy(alpha = 0.38f)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp)
            .background(if (selected) colors.surfaceContainer else colors.background)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) colors.primary else textColor)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = textColor, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(description, color = textColor, style = MaterialTheme.typography.bodyMedium)
        }
        RadioButton(selected = selected, enabled = enabled, onClick = null)
    }
    HorizontalDivider(color = colors.outlineVariant)
}

private class ViewerPreviewPosition(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val maxY = (windowSize.height - popupContentSize.height).coerceAtLeast(0)
        val below = anchorBounds.bottom + gap
        val above = anchorBounds.top - gap - popupContentSize.height
        return IntOffset(
            (anchorBounds.right - popupContentSize.width).coerceIn(0, maxX),
            (if (below <= maxY) below else above).coerceIn(0, maxY),
        )
    }
}

@Composable
private fun ViewerPreview(
    name: String,
    modifier: Modifier,
    allowEditing: Boolean,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onGrant: (Boolean) -> Unit,
) {
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    Popup(
        popupPositionProvider = remember(gap) { ViewerPreviewPosition(gap) },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(modifier, shape = RoundedCornerShape(12.dp), shadowElevation = 8.dp) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ViewerInitials(name, preview = true)
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.share_close))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    val padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    OutlinedButton(onClick = { onGrant(false) }, enabled = enabled, contentPadding = padding) {
                        Text(stringResource(Res.string.share_grant_read))
                    }
                    if (allowEditing) {
                        Button(onClick = { onGrant(true) }, enabled = enabled, contentPadding = padding) {
                            Text(stringResource(Res.string.share_grant_edit))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareViewers(state: ShareSettingsState, viewModel: ShareSettingsViewModel) {
    val settings = state.settings ?: return
    val keyboard = LocalSoftwareKeyboardController.current
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.share_add_by_code).uppercase(), style = MaterialTheme.typography.labelMedium)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.code, onValueChange = viewModel::changeCode,
                    modifier = Modifier.weight(1f), singleLine = true, enabled = !state.busy,
                    placeholder = { Text(stringResource(Res.string.share_code_placeholder)) },
                )
                Button(
                    onClick = {
                        keyboard?.hide()
                        viewModel.findViewer()
                    },
                    enabled = settings.canShare && !state.busy && InviteCode.normalize(state.code) != null,
                    modifier = Modifier.height(56.dp),
                ) { Text(stringResource(Res.string.share_find)) }
            }
            state.candidate?.let { viewer ->
                ViewerPreview(
                    name = viewer.displayName,
                    modifier = Modifier.width(minOf(maxWidth, 380.dp)),
                    allowEditing = !settings.isRace,
                    enabled = settings.canShare && !state.busy,
                    onDismiss = viewModel::dismissCandidate,
                    onGrant = viewModel::addViewer,
                )
            }
        }
        Text(stringResource(Res.string.share_code_hint), style = MaterialTheme.typography.bodySmall)
        if (state.lookupFailed) {
            Text(stringResource(Res.string.share_lookup_failed), color = MaterialTheme.colorScheme.error)
        }
        val viewers = settings.viewers
        if (viewers.isNotEmpty()) {
            Text(stringResource(Res.string.share_viewers).uppercase(), style = MaterialTheme.typography.labelMedium)
            Column(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
            ) {
                viewers.forEachIndexed { index, viewer ->
                    Row(
                        Modifier.fillMaxWidth().padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ViewerInitials(viewer.displayName)
                        Text(viewer.displayName, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        AccessIcon(viewer.canEdit)
                        IconButton(onClick = { viewModel.removeViewer(viewer.uid) }, enabled = !state.busy) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.share_remove_viewer))
                        }
                    }
                    if (index != viewers.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun ShareLinkPanel(url: String, token: String) {
    val clipboard = LocalClipboardManager.current
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.share_link_title).uppercase(), style = MaterialTheme.typography.labelMedium)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Default.Link, contentDescription = null)
            Text("…/c/$token", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { clipboard.setText(AnnotatedString(url)) },
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(Res.string.share_copy), Modifier.padding(start = 8.dp))
            }
            OutlinedButton(
                onClick = { if (!shareText(url)) clipboard.setText(AnnotatedString(url)) },
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(Res.string.share_send), Modifier.padding(start = 8.dp))
            }
        }
        Text(stringResource(Res.string.share_link_help), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun ChronicleListTabs(showShared: Boolean, onChange: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        SegmentedButton(
            selected = !showShared, onClick = { onChange(false) },
            shape = SegmentedButtonDefaults.itemShape(0, 2), icon = {},
        ) { Text(stringResource(Res.string.share_tab_mine)) }
        SegmentedButton(
            selected = showShared, onClick = { onChange(true) },
            shape = SegmentedButtonDefaults.itemShape(1, 2), icon = {},
        ) { Text(stringResource(Res.string.share_tab_available)) }
    }
}

@Composable
internal fun SharedChronicleCards(viewModel: SharedChronicleListViewModel, onOpen: (SharedChronicleItem) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.load() }
    when {
        state.entries.isEmpty() && state.busy -> HLLoadingState()
        state.entries.isEmpty() && state.failed -> Column {
            Error(stringResource(Res.string.share_failed))
            Button(onClick = viewModel::load) { Text(stringResource(Res.string.share_retry)) }
        }
        state.entries.isEmpty() -> HLEmptyState(
            icon = Icons.Default.Visibility, message = stringResource(Res.string.share_empty),
        )
        else -> LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.entries) { entry -> SharedChronicleCard(entry, onOpen) }
            if (state.nextCursor != null) item {
                OutlinedButton(onClick = viewModel::loadMore, enabled = !state.busy) {
                    Text(stringResource(if (state.failed) Res.string.share_retry else Res.string.share_load_more))
                }
            }
        }
    }
}

@Composable
private fun AccessIcon(canEdit: Boolean, modifier: Modifier = Modifier) {
    Icon(
        if (canEdit) Icons.Default.Edit else Icons.Default.Visibility,
        contentDescription = stringResource(if (canEdit) Res.string.share_editing else Res.string.share_view),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun SharedChronicleCard(entry: SharedChronicleItem, onOpen: (SharedChronicleItem) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val summary = entry.summary
    Row(
        Modifier.fillMaxWidth().clip(shape).background(colors.surface).border(1.dp, colors.outlineVariant, shape)
            .clickable { onOpen(entry) }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AccessIcon(
            entry.canEdit,
            modifier = Modifier.size(40.dp).clip(CircleShape).background(colors.surfaceVariant).padding(9.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(summary.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            val race = summary.raceNumber?.let { stringResource(Res.string.share_race_number, it.toString()) }
            val date = summary.creationTime?.let {
                val zone = if (summary.isRace) TimeZone.of("Europe/Moscow") else TimeZone.currentSystemDefault()
                formatDateLocale(Instant.fromEpochMilliseconds(it).toLocalDateTime(zone).date, includeWeekday = false)
            }
            val details = listOfNotNull(summary.ownerName.takeIf(String::isNotBlank), race ?: date).joinToString(" · ")
            if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Icon(
            if (entry.token == null) Icons.Default.Group else Icons.Default.Link,
            contentDescription = stringResource(if (entry.token == null) Res.string.share_for_you else Res.string.share_method_link),
            tint = colors.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SharedChronicleScreen(
    viewModel: SharedChronicleViewModel,
    onBack: () -> Unit,
    onOpened: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val chronicle = state.chronicle
    val zone = remember(chronicle?.timeZone) {
        chronicle?.timeZone?.let { runCatching { TimeZone.of(it) }.getOrNull() } ?: TimeZone.currentSystemDefault()
    }
    val date = chronicle?.creationTime?.let {
        formatDateLocale(Instant.fromEpochMilliseconds(it).toLocalDateTime(zone).date, includeWeekday = false)
    }
    val zoneLabel = if (zone.id == "Europe/Moscow") stringResource(Res.string.share_moscow_time) else zone.id
    val subtitle = listOfNotNull(date, zoneLabel.takeIf { chronicle != null }).joinToString(" · ")
    Column {
        ViewerHeader(chronicle?.name, subtitle, onBack)
        when {
            state.busy -> HLLoadingState()
            chronicle == null -> Error(stringResource(Res.string.share_unavailable))
            else -> {
                LaunchedEffect(chronicle) { onOpened() }
                val records = remember(chronicle.records, zone) {
                    chronicle.records.map { record ->
                        HitchLogRecord(
                            time = Instant.fromEpochMilliseconds(record.timestamp).toLocalDateTime(zone),
                            type = record.type, text = record.text,
                            meetNumber = record.meetNumber,
                            meetRawNumber = record.meetRawNumber,
                            meetNames = record.meetNames,
                            checkpointCode = record.checkpointCode,
                            checkpointDescription = record.checkpointDescription,
                            finishCondition = record.finishCondition,
                            marks = record.marks,
                        ).let { it.copy(text = it.displayText, marks = emptyList()) }
                    }.groupBy { it.time.date }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (chronicle.ownerName.isNotBlank()) ViewerInitials(chronicle.ownerName, onBanner = true)
                    Text(
                        if (chronicle.ownerName.isBlank()) stringResource(Res.string.share_view_description_no_name)
                        else stringResource(Res.string.share_view_description, chronicle.ownerName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    records.forEach { (date, group) ->
                        stickyHeader {
                            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                                DateHeader(date)
                            }
                        }
                        item {
                            val shape = RoundedCornerShape(12.dp)
                            Column(
                                Modifier.padding(horizontal = 16.dp).clip(shape).background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
                            ) {
                                group.forEachIndexed { index, record -> RecordItem(record, index == group.lastIndex, onClick = null) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerHeader(name: String?, subtitle: String, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().height(64.dp).background(colors.surface).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.share_navigate_back))
        }
        Column(Modifier.weight(1f).padding(start = 4.dp, end = 8.dp)) {
            Text(name.orEmpty(), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (name != null) {
            Row(
                Modifier.padding(end = 12.dp).height(32.dp).clip(CircleShape).background(colors.surfaceVariant)
                    .padding(start = 8.dp, end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(stringResource(Res.string.share_view), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    HorizontalDivider(color = colors.outlineVariant)
}

@Composable
private fun ViewerInitials(name: String, onBanner: Boolean = false, preview: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val initials = name.split(" ").filter(String::isNotBlank).take(2).joinToString("") { it.take(1).uppercase() }
    androidx.compose.foundation.layout.Box(
        Modifier.size(when {
            preview -> 40.dp
            onBanner -> 32.dp
            else -> 36.dp
        }).clip(CircleShape).background(when {
            preview -> colors.secondaryContainer
            onBanner -> colors.surface
            else -> colors.primaryContainer
        }),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, style = MaterialTheme.typography.labelLarge,
            color = when {
                preview -> colors.onSecondaryContainer
                onBanner -> colors.primary
                else -> colors.onPrimaryContainer
            })
    }
}
