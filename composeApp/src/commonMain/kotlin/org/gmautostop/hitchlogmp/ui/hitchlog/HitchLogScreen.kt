package org.gmautostop.hitchlogmp.ui.hitchlog

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.chronicle_empty
import hitchlogmp.composeapp.generated.resources.different_record_type
import hitchlogmp.composeapp.generated.resources.edit_chronicle
import hitchlogmp.composeapp.generated.resources.export_csv
import hitchlogmp.composeapp.generated.resources.export_error
import hitchlogmp.composeapp.generated.resources.export_html
import hitchlogmp.composeapp.generated.resources.export_preparing
import hitchlogmp.composeapp.generated.resources.export_text
import hitchlogmp.composeapp.generated.resources.export_title
import hitchlogmp.composeapp.generated.resources.export_xlsx
import hitchlogmp.composeapp.generated.resources.history_menu
import hitchlogmp.composeapp.generated.resources.share_access_title
import hitchlogmp.composeapp.generated.resources.new_record
import hitchlogmp.composeapp.generated.resources.race_chronicle_published
import hitchlogmp.composeapp.generated.resources.race_chronicle_finished
import hitchlogmp.composeapp.generated.resources.race_finished_checkpoint_banner
import hitchlogmp.composeapp.generated.resources.race_finished_time_banner
import hitchlogmp.composeapp.generated.resources.race_moscow_time_subtitle
import hitchlogmp.composeapp.generated.resources.start
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.LogColor
import org.gmautostop.hitchlogmp.domain.model.race.FinishMode
import org.gmautostop.hitchlogmp.export.ExportFormat
import org.gmautostop.hitchlogmp.ui.Error
import org.gmautostop.hitchlogmp.ui.ViewState
import org.gmautostop.hitchlogmp.ui.components.asString
import org.gmautostop.hitchlogmp.ui.designsystem.components.ActionButtonSize
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLActionButton
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLBottomSheet
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLEmptyState
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLLoadingState
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLTopBar
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLSpacing
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.resolve
import org.jetbrains.compose.resources.stringResource

// ── Top-level screen ─────────────────────────────────────────────────────────

@Composable
fun HitchLogScreen(
    viewModel: HitchLogViewModel,
    navigateUp: () -> Unit,
    editLog: (logId: String) -> Unit,
    createRecord: (type: HitchLogRecordType) -> Unit,
    editRecord: (id: String) -> Unit,
    navigateToLogHistory: () -> Unit,
    onOpenRace: (String) -> Unit = {},
    currentUserUid: String? = null,
    sharedEditor: Boolean = false,
    onOpenSharing: () -> Unit = {},
) {
    val state: ViewState<HitchLogState> by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Get string resources in composable context
    val preparingMessage = stringResource(Res.string.export_preparing)
    val errorMessageFormat = stringResource(Res.string.export_error, "")

    // Collect export events
    LaunchedEffect(Unit) {
        viewModel.exportEvents.collect { event ->
            when (event) {
                is HitchLogViewModel.ExportEvent.Preparing -> {
                    snackbarHostState.showSnackbar(preparingMessage)
                }
                is HitchLogViewModel.ExportEvent.Error -> {
                    snackbarHostState.showSnackbar(
                        errorMessageFormat.replace("%1\$s", event.message)
                    )
                }
            }
        }
    }

    when (state) {
        is ViewState.Loading -> HLLoadingState()
        is ViewState.Error -> if (sharedEditor) {
            LaunchedEffect(Unit) { navigateUp() }
        } else {
            Error((state as ViewState.Error).error.displayMessage)
        }
        is ViewState.Show    -> {
            val hitchLogState = (state as ViewState.Show<HitchLogState>).value
            HitchLog(
                state = hitchLogState,
                navigateUp = navigateUp,
                editLog = editLog.takeUnless { sharedEditor },
                createRecord = createRecord,
                editRecord = editRecord,
                navigateToLogHistory = navigateToLogHistory,
                onOpenRace = onOpenRace,
                onOpenSharing = onOpenSharing.takeIf { hitchLogState.ownerUid == currentUserUid },
                snackbarHostState = snackbarHostState,
                onToggleRest = { viewModel.toggleRestDisplay() },
                onExport = { format -> viewModel.export(format) },
                onDeletePossibleDuplicate = viewModel::deletePossibleDuplicate,
            )
        }
    }
}

// ── Main content ─────────────────────────────────────────────────────────────

@Composable
private fun HitchLog(
    state: HitchLogState,
    navigateUp: () -> Unit,
    editLog: ((logId: String) -> Unit)?,
    createRecord: (HitchLogRecordType) -> Unit,
    editRecord: (id: String) -> Unit,
    navigateToLogHistory: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onToggleRest: () -> Unit,
    onExport: (ExportFormat) -> Unit,
    onOpenRace: (String) -> Unit = {},
    onOpenSharing: (() -> Unit)?,
    onDeletePossibleDuplicate: suspend (HitchLogRecord, String) -> AppError? = { _, _ -> null },
) {
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val isRace = state.raceId.isNotBlank()
    val raceTitle = state.raceTitle?.asString()
    val isEmpty = state.records.isEmpty()
    val chronicleLocked = isRace && (state.chroniclesPublished ||
        state.records.any { !it.deleted && it.type == HitchLogRecordType.FINISH })
    val showChronicleProperties = !chronicleLocked && (isRace || !isEmpty)

    var exportMenuExpanded by remember { mutableStateOf(false) }

    // Measured heights of QuickActions panel (null until first measurement)
    var collapsedHeight by remember { mutableStateOf(0.dp) }
    var expandedHeight by remember { mutableStateOf(0.dp) }

    var quickCollapsed by remember { mutableStateOf(false) }
    var sheetOpen by remember { mutableStateOf(false) }
    var duplicateId by remember(state.logId) { mutableStateOf<String?>(null) }
    var dismissedPairs by remember(state.logId) { mutableStateOf(emptySet<Set<String>>()) }
    var deletingDuplicate by remember(state.logId) { mutableStateOf(false) }
    val visibleDuplicates = remember(state.possibleDuplicates, dismissedPairs, chronicleLocked) {
        state.possibleDuplicates.filter { (recordId, match) ->
            (!chronicleLocked || match.type != HitchLogRecordType.FINISH) &&
                setOf(recordId, match.id) !in dismissedPairs
        }
    }
    val duplicate = duplicateId?.let(visibleDuplicates::get)
    val selectedRecord = remember(duplicateId, state.records) { state.records.firstOrNull { it.id == duplicateId } }
    val scope = rememberCoroutineScope()
    val lockedMessage = stringResource(Res.string.race_chronicle_finished)

    // Animated bottom padding based on panel height
    val animatedPanelHeight by animateDpAsState(
        targetValue = if (quickCollapsed) collapsedHeight else expandedHeight,
        label = "panelHeight"
    )

    // Scroll tracking for panel-expand compensation
    var wasAtBottom by remember { mutableStateOf(false) }
    var lastPanelHeight by remember { mutableStateOf(0.dp) }

    val groups = remember(state.records) {
        state.records.sortedBy { it.time }.groupBy { it.time.date }.entries.toList()
    }

    // Frame-accurate scroll compensation while panel expands
    LaunchedEffect(Unit) {
        snapshotFlow { animatedPanelHeight }
            .collect { newHeight ->
                val delta = newHeight - lastPanelHeight
                if (delta > 0.dp && wasAtBottom) {
                    listState.scroll { scrollBy(with(density) { delta.toPx() }) }
                } else if (delta <= 0.dp) {
                    wasAtBottom = false
                }
                lastPanelHeight = newHeight
            }
    }

    var didInitialScroll by remember { mutableStateOf(false) }
    LaunchedEffect(state.records.size, showChronicleProperties) {
        if (state.records.isNotEmpty()) {
            val totalItems = groups.size * 2 + if (showChronicleProperties) 1 else 0
            if (!didInitialScroll) {
                // Instant jump on first load to avoid a visible top→bottom animation
                listState.scrollToItem(totalItems - 1)
                didInitialScroll = true
            } else {
                listState.animateScrollToItem(totalItems - 1)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            HLTopBar(
                title = raceTitle ?: state.logName,
                subtitle = when {
                    chronicleLocked && state.timeZone == "Europe/Moscow" -> stringResource(Res.string.race_moscow_time_subtitle)
                    !isRace -> state.teamId.takeIf(String::isNotEmpty)
                    else -> null
                },
                onNavigateUp = navigateUp,
                barHeight = if (chronicleLocked) 64.dp else 56.dp,
                actions = {
                    if (!chronicleLocked) ChronicleHistoryAction(isEmpty, navigateToLogHistory)

                    // Export icon with menu
                    Box {
                        IconButton(
                            onClick = { exportMenuExpanded = true },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = stringResource(Res.string.share_access_title),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = exportMenuExpanded,
                            onDismissRequest = { exportMenuExpanded = false }
                        ) {
                            if (onOpenSharing != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.share_access_title)) },
                                    onClick = {
                                        exportMenuExpanded = false
                                        onOpenSharing()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.export_text)) },
                                enabled = !isEmpty,
                                onClick = {
                                    exportMenuExpanded = false
                                    onExport(ExportFormat.Text)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.export_csv)) },
                                enabled = !isEmpty,
                                onClick = {
                                    exportMenuExpanded = false
                                    onExport(ExportFormat.Csv)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.export_html)) },
                                enabled = !isEmpty,
                                onClick = {
                                    exportMenuExpanded = false
                                    onExport(ExportFormat.Html)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.export_xlsx)) },
                                enabled = !isEmpty,
                                onClick = {
                                    exportMenuExpanded = false
                                    onExport(ExportFormat.Xlsx)
                                }
                            )
                        }
                    }
                    if (chronicleLocked) ChronicleHistoryAction(isEmpty, navigateToLogHistory)
                }
            )
        }
    ) { innerPadding ->
        Box(
            Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(Modifier.fillMaxSize()) {
                if (isRace || !isEmpty) SummaryCard(
                    summary = state.summary,
                    onToggleRest = onToggleRest,
                    onLegend = if (isRace) ({ onOpenRace(state.raceId) }) else null,
                )
                if (chronicleLocked) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            stringResource(
                                when {
                                    state.chroniclesPublished -> Res.string.race_chronicle_published
                                    state.finishCheckpoint != null && state.finishCheckpoint.finishMode != FinishMode.CONDITION ->
                                        Res.string.race_finished_checkpoint_banner
                                    else -> Res.string.race_finished_time_banner
                                }
                            ),
                            style = HLTypography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Box(Modifier.weight(1f)) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (showChronicleProperties) item(key = "props") {
                            ChroniclePropertiesSection(
                                logName = state.logName,
                                raceTitle = raceTitle,
                                team = if (isRace) state.raceCrew else state.team,
                                comment = state.comment,
                                color = state.color,
                                onEdit = editLog?.let { edit -> { edit(state.logId) } }
                            )
                        }
                        if (isEmpty) item(key = "empty") {
                            HLEmptyState(
                                modifier = if (isRace) Modifier else Modifier.fillParentMaxSize(),
                                icon = Icons.AutoMirrored.Filled.DirectionsWalk,
                                message = stringResource(Res.string.chronicle_empty),
                                primaryAction = if (!chronicleLocked) stringResource(Res.string.start) to { createRecord(HitchLogRecordType.START) } else null,
                                secondaryAction = if (!chronicleLocked) stringResource(Res.string.different_record_type) to { sheetOpen = true } else null
                            )
                        }
                        groups.forEach { (date, items) ->
                            item(key = "header_${date}") {
                                DateHeader(date = date)
                            }
                            item(key = "group_${date}") {
                                RecordGroupCard(
                                    items = items,
                                    chronicleLocked = chronicleLocked,
                                    chroniclesPublished = state.chroniclesPublished,
                                    finishDescription = state.finishCheckpoint?.description,
                                    checkpointsById = state.checkpointsById,
                                    markCrewNumbers = state.markCrewNumbers,
                                    editRecord = editRecord,
                                    recordAuthors = state.recordAuthors,
                                    possibleDuplicates = visibleDuplicates,
                                    onPossibleDuplicate = { duplicateId = it },
                                )
                            }
                        }
                        if (!isEmpty && !chronicleLocked) item {
                            Spacer(Modifier.height(if (quickCollapsed) 88.dp else 200.dp))
                        }
                    }
                    if (!isEmpty && !chronicleLocked) QuickActions(
                        ladder = state.ladder,
                        collapsed = quickCollapsed,
                        onToggle = {
                            wasAtBottom = !listState.canScrollForward
                            quickCollapsed = !quickCollapsed
                        },
                        onPick = { type -> createRecord(type) },
                        onMore = { sheetOpen = true },
                        onHeightMeasured = { isCollapsed, height ->
                            if (isCollapsed) {
                                collapsedHeight = height
                            } else {
                                expandedHeight = height
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }

            if (selectedRecord != null && duplicate != null) {
                val pair = listOf(selectedRecord, duplicate).sortedWith(compareBy({ it.time }, { it.id }))
                PossibleDuplicateSheet(
                    first = pair[0],
                    second = pair[1],
                    authors = state.recordAuthors,
                    canDelete = !deletingDuplicate && !chronicleLocked,
                    onDelete = { record ->
                        if (!deletingDuplicate) {
                            deletingDuplicate = true
                            scope.launch {
                                try {
                                    val otherId = pair.first { it.id != record.id }.id
                                    val error = onDeletePossibleDuplicate(record, otherId)
                                    duplicateId = null
                                    if (error != null) {
                                        snackbarHostState.showSnackbar(
                                            if (error == AppError.RaceChronicleFinished) lockedMessage else error.displayMessage,
                                        )
                                    }
                                } finally {
                                    deletingDuplicate = false
                                }
                            }
                        }
                    },
                    onKeepBoth = {
                        dismissedPairs = dismissedPairs + setOf(setOf(selectedRecord.id, duplicate.id))
                        duplicateId = null
                    },
                    onClose = { duplicateId = null },
                )
            }

            HLBottomSheet(
                open = sheetOpen && !chronicleLocked,
                title = stringResource(Res.string.new_record),
                onClose = { sheetOpen = false },
                content = {
                    Column(
                        Modifier.padding(horizontal = HLSpacing.xl),
                        verticalArrangement = Arrangement.spacedBy(HLSpacing.md)
                    ) {
                        HitchLogRecordType.entries.chunked(3).forEach { row ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(HLSpacing.md)
                            ) {
                                row.forEach { type ->
                                    HLActionButton(
                                        type = type,
                                        size = ActionButtonSize.SHEET,
                                        onClick = { createRecord(type); sheetOpen = false },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun ChronicleHistoryAction(isEmpty: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = !isEmpty) {
        Icon(
            imageVector = Icons.Default.History,
            contentDescription = stringResource(Res.string.history_menu),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isEmpty) 0.38f else 1f),
        )
    }
}

@Composable
private fun ChroniclePropertiesSection(
    logName: String,
    raceTitle: String?,
    team: String?,
    comment: String?,
    color: LogColor,
    onEdit: (() -> Unit)?
) {
    val cardShape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(IntrinsicSize.Min)
            .clip(cardShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
    ) {
        // Left color stripe
        Box(
            modifier = Modifier
                .width(if (raceTitle != null) 6.dp else 12.dp)
                .fillMaxHeight()
                .background(color.resolve())
        )

        // Content
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 16.dp)
        ) {
            // Title row with edit button aligned to the title
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = logName,
                    style = HLTypography.titleMedium.copy(fontSize = if (raceTitle != null) 16.sp else 18.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (onEdit != null) IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(Res.string.edit_chronicle),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (raceTitle != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Flag, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(raceTitle, Modifier.padding(start = 6.dp), style = HLTypography.bodyMedium.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Team
            if (!team.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Group,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = team,
                        style = if (raceTitle == null) HLTypography.bodyLarge else HLTypography.bodyMedium.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    )
                }
            }

            // Comment
            if (!comment.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Chat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Text(
                        text = comment,
                        style = HLTypography.bodyLarge.copy(fontWeight = FontWeight.Normal),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

// ── Previews ─────────────────────────────────────────────────────────────────

/**
 * Preview parameter provider for HitchLogScreen.
 * Provides different states: loading, empty, minimal, full, various scenarios, error.
 */
private class HitchLogStateProvider : PreviewParameterProvider<ViewState<HitchLogState>> {
    override val values = sequenceOf(
        ViewState.Loading,
        ViewState.Show(sampleHitchLogState(records = emptyList())),
        ViewState.Show(sampleHitchLogState(records = sampleMinimalRecords())),
        ViewState.Show(sampleHitchLogState(records = sampleHitchLogRecords())),
        ViewState.Show(sampleHitchLogState(records = sampleInCarRecords())),
        ViewState.Show(sampleHitchLogState(records = sampleRestRecords())),
        ViewState.Show(sampleHitchLogState(records = sampleOffsideRecords())),
        ViewState.Show(sampleHitchLogState(records = sampleFinishedRecords())),
        ViewState.Show(sampleHitchLogState(records = sampleRetiredRecords())),
        ViewState.Error(AppError.NotFound)
    )
}

@Preview
@Composable
private fun HitchLogScreenPreview(
    @PreviewParameter(HitchLogStateProvider::class) state: ViewState<HitchLogState>
) {
    HLTheme {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            when (state) {
                is ViewState.Loading -> HLLoadingState()
                is ViewState.Error -> Error(state.error.displayMessage)
                is ViewState.Show -> {
                    val hitchLogState = state.value
                    HitchLog(
                        state = hitchLogState,
                        navigateUp = {},
                        editLog = {},
                        createRecord = {},
                        editRecord = {},
                        navigateToLogHistory = {},
                        snackbarHostState = remember { SnackbarHostState() },
                        onToggleRest = {},
                        onExport = {},
                        onOpenSharing = null,
                    )
                }
            }
        }
    }
}
