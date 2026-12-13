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
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.gmautostop.hitchlogmp.domain.logic.effectiveStatus
import org.gmautostop.hitchlogmp.domain.logic.groupInfo
import org.gmautostop.hitchlogmp.domain.logic.sortCheckpointsForLegend
import org.gmautostop.hitchlogmp.domain.model.race.*
import org.gmautostop.hitchlogmp.ui.ViewState
import org.gmautostop.hitchlogmp.ui.designsystem.components.*
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.ChipColors
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

@Composable
fun MyRacesScreen(vm: RacesViewModel, onOpenRace: (String) -> Unit, onProfile: () -> Unit, onSection: (HLSection) -> Unit) {
    val state by vm.races.collectAsState()
    Scaffold(bottomBar = { HLNavigationBar(HLSection.Races, onSection, labelTextStyle = RaceText.nav) }) { padding ->
        when (val s = state) {
            ViewState.Loading -> HLLoadingState(Modifier.padding(padding))
            is ViewState.Error -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.race_load_error), style = RaceText.cardTitle)
            }
            is ViewState.Show -> {
                val model = s.value
                Column(Modifier.fillMaxSize().padding(padding)) {
                    HLTopBar(title = stringResource(Res.string.races_title), showNavigationButton = false, onNavigateUp = {}, titleTextStyle = RaceText.screenTitle)
                    if (model.upcoming.isEmpty() && model.past.isEmpty()) {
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
private fun RaceListCard(item: MyRace, onOpen: (String) -> Unit) {
    val race = item.race
    val phase = effectiveStatus(race, kotlin.time.Clock.System.now())
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .clickable { onOpen(race.id) }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(raceListTitle(race), style = RaceText.cardTitle)
                raceRoute(race).takeIf(String::isNotBlank)?.let { Text(it, style = RaceText.body, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            RaceStatusBadge(phase)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            race.startAt?.let {
                MetadataItem(Icons.Default.CalendarMonth, formatRaceDate(it, race.timeZone), Modifier.weight(1f, fill = false))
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
        RacePhase.JUDGING, RacePhase.CLOSED -> Triple(Icons.Default.Flag, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HLStatusBadge(icon, stringResource(raceStatusResource(phase)), background, foreground, labelTextStyle = RaceText.badge, verticalPadding = 4.dp)
}

@Composable
private fun MetadataItem(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Text(text, style = RaceText.metadata, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}

@Composable
private fun raceListTitle(race: Race): String = race.number?.let { stringResource(Res.string.race_competition_title, it.toString()) } ?: stringResource(raceKindResource(race.kind))

@Composable
private fun raceRoute(race: Race): String {
    val name = race.name.trim()
    val competitionTitle = race.number?.let { stringResource(Res.string.race_competition_title, it.toString()) }
    return name.takeIf { it.isNotBlank() && it != competitionTitle }.orEmpty()
}

private fun raceKindResource(kind: RaceKind): StringResource = when (kind) {
    RaceKind.SOLO -> Res.string.race_kind_solo
    RaceKind.PAIR -> Res.string.race_kind_pair
    RaceKind.TEAM -> Res.string.race_kind_team
}

@Composable
fun RaceScreen(vm: RacesViewModel, raceId: String, onBack: () -> Unit, onSection: (HLSection) -> Unit) {
    val state by remember(vm, raceId) { vm.observeRace(raceId) }.collectAsState(initial = ViewState.Loading)
    var tab by remember(raceId) { mutableStateOf(0) }
    val snackbar = remember(raceId) { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showError: (String) -> Unit = { message ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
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
                Column(Modifier.fillMaxSize().padding(padding)) {
                    HLTopBar(
                        title = raceListTitle(d.race),
                        subtitle = listOf(raceRoute(d.race), stringResource(raceStatusResource(d.phase))).filter(String::isNotBlank).joinToString(" · "),
                        onNavigateUp = onBack,
                        titleTextStyle = RaceText.screenTitle,
                        subtitleTextStyle = RaceText.subtitle,
                    )
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        MyCrewCard(d.race, d.participant)
                        TabRow(selectedTabIndex = tab) {
                            Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(Res.string.race_tab_legend), style = RaceText.tab) })
                            Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(Res.string.race_tab_participants), style = RaceText.tab) })
                        }
                        if (tab == 0) LegendContent(d.race, d.checkpoints, showError) else ParticipantContent(d.race, d.participant, d.participants)
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MyCrewCard(race: Race, participant: Participant?) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.race_my_crew).uppercase(), style = RaceText.crewLabel, letterSpacing = 0.5.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .8f))
            participant?.raceNumber?.let { Text(stringResource(Res.string.race_number, it.toString()), style = RaceText.crewNumber, color = MaterialTheme.colorScheme.onPrimaryContainer) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            participant?.members?.sortedBy { if (it.role == MemberRole.LEADER) 0 else 1 }?.forEach { member ->
                val role = when (member.role) {
                    MemberRole.LEADER -> if (member.sex == Sex.F) Res.string.race_role_leader_feminine else Res.string.race_role_leader
                    MemberRole.FOLLOWER -> if (member.sex == Sex.F) Res.string.race_role_follower_feminine else Res.string.race_role_follower
                }
                Text(
                    buildString {
                        append(member.name)
                        if (member.name.isNotBlank()) append(" · ")
                        append(stringResource(role))
                    },
                    style = RaceText.crewMember,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        if (participant == null) Text(stringResource(Res.string.race_crew_unavailable), style = RaceText.crewMember, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun LegendContent(race: Race, checkpoints: List<Checkpoint>, showError: (String) -> Unit) {
    val uriHandler = LocalUriHandler.current
    val legend = race.legend
    val sorted = sortCheckpointsForLegend(checkpoints)
    val finish = sorted.firstOrNull { it.code == FINISH_CODE }
    val groups = sorted.filter { it.code != FINISH_CODE }.groupBy { cp ->
        val info = cp.groupInfo()
        when {
            info.isFloating -> "floating"
            else -> "${info.group}"
        }
    }.values.toList()
    val hasDetails = legend.freeText.isNotBlank() || legend.startPlace.isNotBlank() || race.startAt != null || legend.startType.isNotBlank() ||
        checkpoints.isNotEmpty() || legend.mapUrl.isNullOrBlank().not() || legend.restMinutes != null || legend.restParts != null ||
        legend.controlTimeMinutes != null || legend.safetyDeadline != null || legend.closures.isNotEmpty() || legend.closuresNote.isNotBlank() || legend.arbiterText.isNotBlank()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!hasDetails) EmptyPanel(Icons.Default.Map, stringResource(Res.string.race_legend_empty_title), stringResource(Res.string.race_legend_empty_message))
        else {
            legend.mapUrl?.takeIf(String::isNotBlank)?.let { url ->
                val errorMessage = stringResource(Res.string.race_map_unavailable)
                HLButton(onClick = { if (!openMapLink(url, uriHandler::openUri)) showError(errorMessage) }, modifier = Modifier.fillMaxWidth().height(44.dp), variant = ButtonVariant.Outlined) {
                    Icon(Icons.Default.Map, null, Modifier.size(18.dp)); Text(stringResource(Res.string.race_map), style = RaceText.button)
                }
            }
            if (race.startAt != null || legend.startPlace.isNotBlank() || legend.startType.isNotBlank()) {
                DetailCard {
                    DetailRowIcon(Icons.Default.Timer) {
                        Text(stringResource(Res.string.race_start_date, race.startAt?.let { formatRaceDate(it, race.timeZone) }.orEmpty()), style = RaceText.startTitle)
                        listOf(legend.startPlace, legend.startType).filter(String::isNotBlank).forEach { Text(it, style = RaceText.body, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
            groups.forEach { cps -> CheckpointGroupCard(cps) }
            finish?.let { CheckpointGroupCard(listOf(it), finish = true) }
            val limitRows = buildList {
                legend.restMinutes?.let { add(Triple(Icons.Default.Hotel, Res.string.race_rest, minutesText(it))) }
                legend.restParts?.let { if (legend.restMinutes == null) add(Triple(Icons.Default.Hotel, Res.string.race_rest, stringResource(Res.string.race_rest_parts, it))) }
                legend.controlTimeMinutes?.let { add(Triple(Icons.Default.Timer, Res.string.race_control_time, minutesText(it))) }
                legend.safetyDeadline?.let { add(Triple(Icons.Default.CalendarMonth, Res.string.race_safety_deadline, formatRaceDate(it, race.timeZone))) }
            }
            if (limitRows.isNotEmpty()) DetailCard {
                limitRows.forEachIndexed { index, row ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DetailRowIcon(row.first, horizontalPadding = 16.dp, verticalPadding = 12.dp) {
                        Text(stringResource(row.second), style = RaceText.detailLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(row.third, style = RaceText.detailValue)
                    }
                }
            }
            if (legend.closures.isNotEmpty() || legend.closuresNote.isNotBlank()) DetailCard {
                DetailRowIcon(Icons.Default.Block, horizontalPadding = 16.dp, verticalPadding = 12.dp) {
                    Text(stringResource(Res.string.race_closures), style = RaceText.detailLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    legend.closures.forEach { Text(it, style = RaceText.detailValue) }
                    if (legend.closuresNote.isNotBlank()) Text(legend.closuresNote, style = RaceText.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (legend.arbiterText.isNotBlank()) DetailCard {
                DetailRowIcon(Icons.Default.SupportAgent, horizontalPadding = 16.dp, verticalPadding = 12.dp) {
                    Text(stringResource(Res.string.race_arbiter_text_label), style = RaceText.detailLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(legend.arbiterText, style = RaceText.detailValue)
                }
            }
        }
        if (race.arbiterInfo.isNotEmpty()) ArbiterCard(race.arbiterInfo, showError)
        additionalInformationText(legend)?.let { additionalInfo ->
            HLCard(Modifier.fillMaxWidth()) {
                Text(additionalInfo, style = RaceText.detailValue, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun CheckpointGroupCard(checkpoints: List<Checkpoint>, finish: Boolean = false) {
    if (checkpoints.isEmpty()) return
    val floating = !finish && checkpoints.first().groupInfo().isFloating
    DetailCard {
        if (floating) {
            Text(
                stringResource(Res.string.race_checkpoint_floating),
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                style = RaceText.groupHint,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        checkpoints.forEachIndexed { index, cp ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 66.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                CheckpointNumber(cp.code, finish = finish, floating = floating)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (finish) stringResource(Res.string.race_finish) else stringResource(Res.string.race_checkpoint_title, cp.code), style = RaceText.checkpointTitle)
                    if (cp.description.isNotBlank()) Text(cp.description, style = RaceText.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun ArbiterCard(arbiters: Map<String, ArbiterInfo>, showError: (String) -> Unit) {
    val uriHandler = LocalUriHandler.current
    DetailCard {
        DetailRowIcon(Icons.Default.SupportAgent, horizontalPadding = 16.dp, verticalPadding = 12.dp) {
            Text(stringResource(Res.string.race_arbiter_label), style = RaceText.detailLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
            arbiters.values.forEach { arbiter ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(arbiter.name, style = RaceText.detailValue)
                    arbiter.contact?.takeIf(String::isNotBlank)?.let { contact ->
                        val errorMessage = stringResource(Res.string.race_contact_unavailable)
                        Text(contact, style = RaceText.detailValue, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable {
                            val uri = when {
                                contact.startsWith("+") || contact.filter(Char::isDigit).length >= 7 -> "tel:$contact"
                                contact.startsWith("http://") || contact.startsWith("https://") -> contact
                                contact.startsWith("@") -> "https://t.me/${contact.drop(1)}"
                                contact.startsWith("t.me/") -> "https://$contact"
                                else -> null
                            }
                            if (uri != null && !tryOpenLink(uri, uriHandler::openUri)) showError(errorMessage)
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun ParticipantContent(race: Race, me: Participant?, participants: List<PublicParticipant>) {
    if (race.participantsPublishedAt == null) {
        EmptyPanel(Icons.Default.Groups, stringResource(Res.string.race_participants_empty_title), stringResource(Res.string.race_participants_empty_message)); return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.race_participants_count, participants.size), Modifier.padding(horizontal = 4.dp), style = RaceText.metadata, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))) {
            participants.forEachIndexed { index, p ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val isMe = p.id == me?.id
                Row(Modifier.fillMaxWidth().background(if (isMe) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent).padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = p.raceNumber?.let { stringResource(Res.string.race_participant_number, it.toString()) }.orEmpty(),
                        modifier = Modifier.widthIn(min = 40.dp),
                        style = RaceText.participantNumber,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                    )
                    Column(Modifier.weight(1f)) {
                        if (p.leaderName.isNotBlank()) Text(p.leaderName, style = RaceText.participantName)
                        p.followerNames.forEach { Text(it, style = RaceText.participantName) }
                    }
                    if (isMe) {
                        Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(8.dp)) {
                            Text(stringResource(Res.string.race_you), Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = RaceText.chip, color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                    Text(stringResource(raceCategoryResource(p.category)), Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp), style = RaceText.chip, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

internal fun additionalInformationText(legend: Legend): String? = legend.freeText.takeIf(String::isNotBlank)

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
    val screenTitle = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium)
    val subtitle = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
    val cardTitle = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    val body = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
    val metadata = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal)
    val badge = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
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

private fun minutesText(minutes: Int): String = "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"

@Composable
private fun raceStatusResource(phase: RacePhase): StringResource = when (phase) {
    RacePhase.DRAFT -> Res.string.race_status_draft
    RacePhase.PUBLISHED -> Res.string.race_status_published
    RacePhase.RUNNING -> Res.string.race_status_running
    RacePhase.JUDGING -> Res.string.race_status_judging
    RacePhase.CLOSED -> Res.string.race_status_closed
}

@Composable
private fun raceCategoryResource(category: CrewCategory): StringResource = when (category) {
    CrewCategory.MALE -> Res.string.race_category_male
    CrewCategory.FEMALE -> Res.string.race_category_female
    CrewCategory.MIXED -> Res.string.race_category_mixed
}

@Composable
private fun formatRaceDate(instant: Instant, zone: String): String {
    val d = instant.toLocalDateTime(TimeZone.of(zone))
    val month = when (d.month.ordinal + 1) {
        1 -> Res.string.race_month_january; 2 -> Res.string.race_month_february; 3 -> Res.string.race_month_march
        4 -> Res.string.race_month_april; 5 -> Res.string.race_month_may; 6 -> Res.string.race_month_june
        7 -> Res.string.race_month_july; 8 -> Res.string.race_month_august; 9 -> Res.string.race_month_september
        10 -> Res.string.race_month_october; 11 -> Res.string.race_month_november; else -> Res.string.race_month_december
    }
    return stringResource(Res.string.race_date_format, d.hour.toString().padStart(2, '0'), d.minute.toString().padStart(2, '0'), d.day.toString(), stringResource(month), d.year.toString())
}
