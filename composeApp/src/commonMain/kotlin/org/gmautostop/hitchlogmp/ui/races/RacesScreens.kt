package org.gmautostop.hitchlogmp.ui.races

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import androidx.compose.runtime.LaunchedEffect
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.ui.ViewState
import org.gmautostop.hitchlogmp.ui.components.asString
import org.gmautostop.hitchlogmp.ui.designsystem.components.*
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.ChipColors
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun MyRacesRoot(vm: MyRacesViewModel, onOpenRace: (String) -> Unit, onProfile: () -> Unit, onSection: (HLSection) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    MyRacesScreen(state, onOpenRace, onProfile, onSection)
}

@Composable
private fun MyRacesScreen(state: ViewState<MyRacesState>, onOpenRace: (String) -> Unit, onProfile: () -> Unit, onSection: (HLSection) -> Unit) {
    Scaffold(bottomBar = { HLNavigationBar(HLSection.Races, onSection, labelTextStyle = RaceText.nav) }) { padding ->
        when (val s = state) {
            ViewState.Loading -> HLLoadingState(Modifier.padding(padding))
            is ViewState.Error -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.race_load_error), style = RaceText.cardTitle)
            }
            is ViewState.Show -> {
                val model = s.value
                Column(Modifier.fillMaxSize().padding(padding)) {
                    HLTopBar(title = stringResource(Res.string.races_title), showNavigationButton = false, onNavigateUp = {})
                    if (model.isEmpty) {
                        RaceEmptyPanel(
                            icon = Icons.Default.Flag,
                            title = stringResource(Res.string.races_empty_title),
                            description = stringResource(Res.string.races_empty_message),
                            action = stringResource(Res.string.races_empty_profile) to onProfile,
                            modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                            iconSize = 64.dp,
                            actionIcon = Icons.Default.QrCode2,
                        )
                    } else {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            if (model.upcoming.isNotEmpty()) {
                                HLSectionHeader(text = stringResource(Res.string.races_upcoming), textStyle = RaceText.sectionHeader, containerColor = Color.Transparent, outerPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp))
                                model.upcoming.forEach { RaceListCard(it, onOpenRace) }
                            }
                            if (model.past.isNotEmpty()) {
                                HLSectionHeader(text = stringResource(Res.string.races_past), textStyle = RaceText.sectionHeader, containerColor = Color.Transparent, outerPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp))
                                model.past.forEach { RaceListCard(it, onOpenRace) }
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RaceListCard(item: RaceCardUi, onOpen: (String) -> Unit) {
    val title = item.title.asString()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .clickable { onOpen(item.id) }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = RaceText.cardTitle)
                item.route?.takeUnless { it == title }?.let { Text(it, style = RaceText.body, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            RaceStatusBadge(item.phase)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            item.start?.let {
                MetadataItem(Icons.Default.CalendarMonth, it, Modifier.weight(1f, fill = false))
            }
            item.participantNumber?.let {
                MetadataItem(Icons.Default.Label, stringResource(Res.string.race_your_number, it.toString()))
            }
        }
    }
}

@Composable
private fun RaceStatusBadge(phase: RacePhase) {
    val (icon, background, foreground) = when (phase) {
        RacePhase.DRAFT -> Triple(Icons.Default.Flag, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        RacePhase.PUBLISHED -> Triple(Icons.Default.Flag, Color(0xFFFFF0A0), Color(0xFF1A1400))
        RacePhase.RUNNING -> Triple(Icons.Default.Timer, Color(0xFFD9E2FF), Color(0xFF001258))
        RacePhase.JUDGING, RacePhase.CLOSED, RacePhase.CANCELLING, RacePhase.CANCELLED -> Triple(Icons.Default.Flag, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HLStatusBadge(icon, stringResource(raceStatusResource(phase)), background, foreground)
}

@Composable
private fun MetadataItem(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Text(text, style = RaceText.metadata, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}

@Composable
internal fun RaceRoot(vm: RaceDetailViewModel, onBack: () -> Unit, onSection: (HLSection) -> Unit, onOpenLog: (String) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    RaceScreen(state, vm.events, vm::selectTab, onBack, onSection, onOpenLog, vm::showChronicleSheet, vm::dismissChronicleSheet, vm::createRaceChronicle, vm::selectChronicle, vm::attachSelectedChronicle)
}

@Composable
private fun RaceScreen(
    state: ViewState<RaceDetailState>,
    events: Flow<RaceDetailEvent>,
    onSelectTab: (RaceTab) -> Unit,
    onBack: () -> Unit,
    onSection: (HLSection) -> Unit,
    onOpenLog: (String) -> Unit,
    onOpenLinkSheet: () -> Unit,
    onDismissLinkSheet: () -> Unit,
    onCreateRaceLog: (String) -> Unit,
    onSelectLog: (String) -> Unit,
    onAttachLog: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showError: (String) -> Unit = { message ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }
    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                is RaceDetailEvent.ChronicleCreated -> onOpenLog(event.logId)
                is RaceDetailEvent.OperationFailed -> showError(event.error.displayMessage)
            }
        }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { HLNavigationBar(HLSection.Races, onSection, labelTextStyle = RaceText.nav) },
    ) { padding ->
        when (val s = state) {
            ViewState.Loading -> HLLoadingState(Modifier.padding(padding))
            is ViewState.Error -> Column(Modifier.fillMaxSize().padding(padding).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(Res.string.race_load_error), style = RaceText.cardTitle)
                Spacer(Modifier.height(12.dp)); HLButton(onClick = onBack, variant = ButtonVariant.Tonal) { Text(stringResource(Res.string.race_back_to_list), style = RaceText.button) }
            }
            is ViewState.Show -> {
                val d = s.value
                val title = d.header.title.asString()
                val route = d.header.route?.takeUnless { it == title }
                val status = stringResource(raceStatusResource(d.header.phase))
                Column(Modifier.fillMaxSize().padding(padding)) {
                    HLTopBar(title = title, subtitle = route?.let { "$it · $status" } ?: status, onNavigateUp = onBack)
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        MyCrewCard(
                            d.header.participantNumber,
                            d.crew,
                            d.raceLog,
                            d.hasCheckedRaceLogs && d.race?.cancellation == null,
                            onOpenLinkSheet,
                            onOpenLog,
                        )
                        TabRow(selectedTabIndex = d.tab.ordinal) {
                            Tab(d.tab == RaceTab.LEGEND, { onSelectTab(RaceTab.LEGEND) }, text = { Text(stringResource(Res.string.race_tab_legend), style = RaceText.tab) })
                            Tab(d.tab == RaceTab.PARTICIPANTS, { onSelectTab(RaceTab.PARTICIPANTS) }, text = { Text(stringResource(Res.string.race_tab_participants), style = RaceText.tab) })
                        }
                        when (d.tab) {
                            RaceTab.LEGEND -> LegendContent(d.legend, showError)
                            RaceTab.PARTICIPANTS -> ParticipantContent(d.participants)
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                    if (d.race != null) {
                        RaceChronicleLinkSheet(
                            visible = d.linkSheetVisible,
                            raceTitle = title,
                            logs = d.linkableLogs,
                            selectedLogId = d.selectedChronicleId,
                            isLoading = d.isLinkingChronicle,
                            onClose = onDismissLinkSheet,
                            onCreate = { onCreateRaceLog(title) },
                            onSelect = onSelectLog,
                            onAttach = onAttachLog,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MyCrewCard(number: Int?, crew: List<CrewMemberUi>?, raceLog: HitchLog?, hasCheckedRaceLogs: Boolean, onAddChronicle: () -> Unit, onOpenLog: (String) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.race_my_crew).uppercase(), style = RaceText.crewLabel, letterSpacing = 0.5.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .8f))
            number?.let { Text(stringResource(Res.string.race_number, it.toString()), style = RaceText.crewNumber, color = MaterialTheme.colorScheme.onPrimaryContainer) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            crew?.forEach { member ->
                val role = stringResource(member.role)
                Text(
                    member.name?.let { "$it · $role" } ?: role,
                    style = RaceText.crewMember,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        if (crew == null) Text(stringResource(Res.string.race_crew_unavailable), style = RaceText.crewMember, color = MaterialTheme.colorScheme.onPrimaryContainer)
        when {
            raceLog != null -> Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface)
                    .clickable { onOpenLog(raceLog.id) }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Default.AutoStories, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Res.string.race_chronicle_title), style = RaceText.metadata, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(raceLog.name, style = RaceText.crewMember, color = MaterialTheme.colorScheme.onSurface)
                }
                Icon(Icons.Default.Label, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            crew != null && hasCheckedRaceLogs -> HLButton(onClick = onAddChronicle, variant = ButtonVariant.Filled) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(Res.string.race_add_chronicle), style = RaceText.button)
            }
        }
    }
}

@Composable
private fun LegendContent(legend: LegendUi, showError: (String) -> Unit) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (legend.isEmpty) EmptyPanel(Icons.Default.Map, stringResource(Res.string.race_legend_empty_title), stringResource(Res.string.race_legend_empty_message))
        else {
            legend.mapUrl?.let { url ->
                val errorMessage = stringResource(Res.string.race_map_unavailable)
                HLButton(onClick = { if (!openMapLink(url, uriHandler::openUri)) showError(errorMessage) }, modifier = Modifier.fillMaxWidth().height(44.dp), variant = ButtonVariant.Outlined) {
                    Icon(Icons.Default.Map, null, Modifier.size(18.dp)); Text(stringResource(Res.string.race_map), style = RaceText.button)
                }
            }
            if (legend.hasStart) {
                DetailCard {
                    DetailRowIcon(Icons.Default.Timer) {
                        val title = legend.start?.let { stringResource(Res.string.race_start_date, it) } ?: stringResource(Res.string.race_start)
                        Text(title, style = RaceText.startTitle)
                        legend.startDetails.forEach { Text(it, style = RaceText.body, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
            legend.groups.forEach { CheckpointGroupCard(it) }
            if (legend.limits.isNotEmpty()) DetailCard {
                legend.limits.forEachIndexed { index, row ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val icon = when (row.label) {
                        Res.string.race_rest -> Icons.Default.Hotel
                        Res.string.race_control_time -> Icons.Default.Timer
                        else -> Icons.Default.CalendarMonth
                    }
                    DetailRowIcon(icon, horizontalPadding = 16.dp, verticalPadding = 12.dp) {
                        Text(stringResource(row.label), style = RaceText.detailLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(row.value.asString(), style = RaceText.detailValue)
                    }
                }
            }
            if (legend.closures.isNotEmpty() || legend.closuresNote != null) DetailCard {
                DetailRowIcon(Icons.Default.Block, horizontalPadding = 16.dp, verticalPadding = 12.dp) {
                    Text(stringResource(Res.string.race_closures), style = RaceText.detailLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    legend.closures.forEach { Text(it, style = RaceText.detailValue) }
                    if (legend.closuresNote != null) Text(legend.closuresNote, style = RaceText.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (legend.arbiters.isNotEmpty()) ArbiterCard(legend.arbiters, showError)
        legend.additionalInfo?.let { additionalInfo ->
            HLCard(Modifier.fillMaxWidth()) {
                Text(additionalInfo, style = RaceText.detailValue, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun CheckpointGroupCard(group: CheckpointGroupUi) {
    DetailCard {
        if (group.isFloating) {
            Text(
                stringResource(Res.string.race_checkpoint_floating),
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                style = RaceText.groupHint,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        group.points.forEachIndexed { index, cp ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 66.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                CheckpointNumber(cp.code, finish = group.isFinish, floating = group.isFloating)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (group.isFinish) stringResource(Res.string.race_finish) else stringResource(Res.string.race_checkpoint_title, cp.code), style = RaceText.checkpointTitle)
                    if (cp.description.isNotBlank()) Text(cp.description, style = RaceText.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (cp.coordinates.isNotBlank()) Text(cp.coordinates, style = RaceText.body)
                }
            }
        }
    }
}

@Composable
private fun CheckpointNumber(code: String, finish: Boolean, floating: Boolean) {
    val colors = when {
        finish -> ChipColors(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
        floating -> ChipColors(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary)
        else -> ChipColors(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
    }
    val badgeSize = if (code.length > 2) 44.dp else 36.dp
    Box(Modifier.size(width = badgeSize, height = 36.dp).clip(CircleShape).background(colors.bg)
        .then(colors.stroke?.let { Modifier.border(1.dp, it, CircleShape) } ?: Modifier), contentAlignment = Alignment.Center) {
        Text(code, color = colors.fg, style = RaceText.checkpointNumber)
    }
}

@Composable
private fun ArbiterCard(arbiters: List<ArbiterUi>, showError: (String) -> Unit) {
    val uriHandler = LocalUriHandler.current
    DetailCard {
        DetailRowIcon(Icons.Default.SupportAgent, horizontalPadding = 16.dp, verticalPadding = 12.dp) {
            Text(stringResource(Res.string.race_arbiter_label), style = RaceText.detailLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
            arbiters.forEach { arbiter ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(arbiter.name, style = RaceText.detailValue)
                    arbiter.contact?.let { contact ->
                        val uri = arbiter.uri
                        if (uri == null) {
                            Text(contact, style = RaceText.detailValue)
                        } else {
                            val errorMessage = stringResource(Res.string.race_contact_unavailable)
                            Text(contact, style = RaceText.detailValue, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable {
                                if (!tryOpenLink(uri, uriHandler::openUri)) showError(errorMessage)
                            })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParticipantContent(participants: List<ParticipantUi>?) {
    if (participants == null) {
        EmptyPanel(Icons.Default.Groups, stringResource(Res.string.race_participants_empty_title), stringResource(Res.string.race_participants_empty_message)); return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.race_participants_count, participants.size), Modifier.padding(horizontal = 4.dp), style = RaceText.metadata, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))) {
            participants.forEachIndexed { index, p ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth().background(if (p.isMe) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent).padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = p.raceNumber?.let { stringResource(Res.string.race_participant_number, it.toString()) }.orEmpty(),
                        modifier = Modifier.widthIn(min = 40.dp),
                        style = RaceText.participantNumber,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                    )
                    Column(Modifier.weight(1f)) {
                        p.names.forEach { Text(it, style = RaceText.participantName) }
                    }
                    if (p.isMe) {
                        Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(8.dp)) {
                            Text(stringResource(Res.string.race_you), Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = RaceText.chip, color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                    Text(stringResource(p.category), Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp), style = RaceText.chip, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun EmptyPanel(icon: ImageVector, title: String, message: String) {
    RaceEmptyPanel(
        icon = icon,
        title = title,
        description = message,
        modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp).padding(horizontal = 32.dp, vertical = 48.dp),
        iconSize = 56.dp,
    )
}

@Composable
private fun DetailCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)), content = content)
}

@Composable
private fun DetailRowIcon(
    icon: ImageVector,
    horizontalPadding: androidx.compose.ui.unit.Dp = 14.dp,
    verticalPadding: androidx.compose.ui.unit.Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = verticalPadding), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp).padding(top = 1.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
    }
}

@Composable
private fun RaceEmptyPanel(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    iconSize: androidx.compose.ui.unit.Dp = 56.dp,
    action: Pair<String, () -> Unit>? = null,
    actionIcon: ImageVector? = null,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.size(iconSize))
        Spacer(Modifier.height(16.dp))
        Text(title, style = RaceText.emptyTitle, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(description, style = RaceText.emptyBody, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 300.dp))
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            HLButton(
                onClick = action.second,
                variant = ButtonVariant.Tonal,
                modifier = Modifier.height(44.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 20.dp),
                buttonHeight = 44.dp,
                leadingIcon = actionIcon?.let { image -> { Icon(image, contentDescription = null, modifier = Modifier.size(18.dp)) } },
            ) {
                Text(action.first, style = RaceText.button)
            }
        }
    }
}

private object RaceText {
    val cardTitle = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    val body = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
    val metadata = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal)
    val sectionHeader = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp)
    val crewLabel = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val crewNumber = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium)
    val crewMember = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal)
    val tab = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp)
    val button = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val startTitle = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    val groupHint = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
    val checkpointTitle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    val checkpointNumber = TextStyle(fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
    val detailLabel = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
    val detailValue = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal)
    val participantNumber = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    val participantName = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal)
    val chip = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val nav = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val emptyTitle = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    val emptyBody = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
}

private fun raceStatusResource(phase: RacePhase): StringResource = when (phase) {
    RacePhase.DRAFT -> Res.string.race_status_draft
    RacePhase.PUBLISHED -> Res.string.race_status_published
    RacePhase.RUNNING -> Res.string.race_status_running
    RacePhase.JUDGING -> Res.string.race_status_judging
    RacePhase.CLOSED -> Res.string.race_status_closed
    RacePhase.CANCELLING -> Res.string.race_status_cancelling
    RacePhase.CANCELLED -> Res.string.race_status_cancelled
}
