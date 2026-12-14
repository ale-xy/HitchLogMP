package org.gmautostop.hitchlogmp.ui.races

import hitchlogmp.composeapp.generated.resources.*
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.gmautostop.hitchlogmp.domain.logic.effectiveStatus
import org.gmautostop.hitchlogmp.domain.logic.groupInfo
import org.gmautostop.hitchlogmp.domain.logic.groupMyRaces
import org.gmautostop.hitchlogmp.domain.logic.sortCheckpointsForLegend
import org.gmautostop.hitchlogmp.domain.logic.zone
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.logic.chronicleTimeZone
import org.gmautostop.hitchlogmp.dateFormat
import org.gmautostop.hitchlogmp.toLocalDateTime
import org.gmautostop.hitchlogmp.domain.model.race.*
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.formatDateLocale
import org.gmautostop.hitchlogmp.ui.ViewState
import org.gmautostop.hitchlogmp.ui.components.UiText
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Instant

internal data class MyRacesState(val upcoming: List<RaceCardUi> = emptyList(), val past: List<RaceCardUi> = emptyList()) {
    val isEmpty get() = upcoming.isEmpty() && past.isEmpty()
}

internal data class RaceCardUi(
    val id: String,
    val title: UiText,
    val route: String?,
    val phase: RacePhase,
    val start: String?,
    val participantNumber: Int?,
)

internal data class RaceDetailState(
    val header: RaceCardUi,
    val race: Race?,
    val participant: Participant?,
    val crew: List<CrewMemberUi>?,
    val legend: LegendUi,
    val participants: List<ParticipantUi>?,
    val tab: RaceTab = RaceTab.LEGEND,
    val raceLog: HitchLog? = null,
    val hasCheckedRaceLogs: Boolean = false,
    val linkSheetVisible: Boolean = false,
    val linkableLogs: List<LinkableChronicleUi> = emptyList(),
    val selectedChronicleId: String? = null,
    val isLinkingChronicle: Boolean = false,
)

internal data class CrewMemberUi(val name: String?, val role: StringResource)
internal data class LinkableChronicleUi(val id: String, val name: String, val subtitle: String?)
internal data class ParticipantUi(val raceNumber: Int?, val names: List<String>, val category: StringResource, val isMe: Boolean)
internal data class ArbiterUi(val name: String, val contact: String?, val uri: String?)
internal data class CheckpointGroupUi(val points: List<Checkpoint>, val isFloating: Boolean, val isFinish: Boolean)
internal data class LimitUi(val label: StringResource, val value: UiText)

internal data class LegendUi(
    val mapUrl: String?,
    val start: String?,
    val startDetails: List<String>,
    val groups: List<CheckpointGroupUi>,
    val limits: List<LimitUi>,
    val closures: List<String>,
    val closuresNote: String?,
    val arbiterText: String?,
    val arbiters: List<ArbiterUi>,
    val additionalInfo: String?,
) {
    val hasStart get() = start != null || startDetails.isNotEmpty()
    val isEmpty get() = !hasStart && mapUrl == null && groups.isEmpty() && limits.isEmpty() &&
        closures.isEmpty() && closuresNote == null && arbiterText == null && additionalInfo == null
}

internal fun mapMyRaces(response: Response<List<MyRace>>, now: Instant): ViewState<MyRacesState> = when (response) {
    is Response.Loading -> ViewState.Loading
    is Response.Failure -> ViewState.Error(response.error)
    is Response.Success -> {
        val groups = groupMyRaces(response.data, now)
        fun MyRace.card() = race.toCard(now, participantNumber)
        ViewState.Show(MyRacesState(groups.upcoming.map { it.card() }, groups.past.map { it.card() }))
    }
}

internal fun Race.displayTitle() = number?.let { UiText.StringResourceRef(Res.string.race_competition_title, arrayOf(it.toString())) }
        ?: UiText.StringResourceRef(when (kind) {
            RaceKind.SOLO -> Res.string.race_kind_solo
            RaceKind.PAIR -> Res.string.race_kind_pair
            RaceKind.TEAM -> Res.string.race_kind_team
        })

private fun Race.toCard(now: Instant, participantNumber: Int?) = RaceCardUi(
    id = id,
    title = displayTitle(),
    route = name.trim().takeIf(String::isNotBlank),
    phase = effectiveStatus(this, now),
    start = startAt?.formatRaceDate(zone()),
    participantNumber = participantNumber,
)

internal fun mapRaceDetail(
    race: Response<Race>,
    participant: Response<Participant?>,
    checkpoints: Response<List<Checkpoint>>,
    participants: Response<List<PublicParticipant>>,
    now: Instant,
): ViewState<RaceDetailState> {
    for (response in listOf(race, participant, checkpoints, participants)) {
        if (response is Response.Failure) return ViewState.Error(response.error)
    }
    if (race !is Response.Success || participant !is Response.Success ||
        checkpoints !is Response.Success || participants !is Response.Success
    ) return ViewState.Loading

    val me = participant.data
    val header = race.data.toCard(now, me?.raceNumber)
    val crew = me?.members?.sortedBy { it.role != MemberRole.LEADER }?.map { member ->
        val role = when (member.role) {
            MemberRole.LEADER -> if (member.sex == Sex.F) Res.string.race_role_leader_feminine else Res.string.race_role_leader
            MemberRole.FOLLOWER -> if (member.sex == Sex.F) Res.string.race_role_follower_feminine else Res.string.race_role_follower
        }
        CrewMemberUi(member.name.takeIf(String::isNotBlank), role)
    }
    val published = race.data.participantsPublishedAt?.let {
        participants.data.map { entry ->
            val category = when (entry.category) {
                CrewCategory.MALE -> Res.string.race_category_male
                CrewCategory.FEMALE -> Res.string.race_category_female
                CrewCategory.MIXED -> Res.string.race_category_mixed
            }
            val names = (listOf(entry.leaderName) + entry.followerNames).filter(String::isNotBlank)
            ParticipantUi(entry.raceNumber, names, category, entry.id == me?.id)
        }
    }
    return ViewState.Show(RaceDetailState(header, race.data, me, crew, race.data.toLegendUi(header.start, checkpoints.data), published))
}

private fun Race.toLegendUi(start: String?, checkpoints: List<Checkpoint>): LegendUi {
    val groups = sortCheckpointsForLegend(checkpoints)
        .groupBy { (it.code == FINISH_CODE) to it.groupInfo().group }
        .map { (key, points) ->
            val (finish, group) = key
            CheckpointGroupUi(points, isFloating = !finish && group == null, isFinish = finish)
        }
    val limits = buildList {
        val rest = legend.restMinutes?.let { minutes ->
            val duration = minutesText(minutes)
            UiText.DynamicString(legend.restParts?.let { "$duration/$it" } ?: duration)
        } ?: legend.restParts?.let { UiText.StringResourceRef(Res.string.race_rest_parts, arrayOf(it)) }
        rest?.let { add(LimitUi(Res.string.race_rest, it)) }
        legend.controlTimeMinutes?.let { add(LimitUi(Res.string.race_control_time, UiText.DynamicString(minutesText(it)))) }
        legend.safetyDeadline?.let { add(LimitUi(Res.string.race_safety_deadline, UiText.DynamicString(it.formatRaceDate(zone())))) }
    }
    return LegendUi(
        mapUrl = legend.mapUrl?.takeIf(String::isNotBlank),
        start = start,
        startDetails = listOf(legend.startPlace, legend.startCoords, legend.startType).filter(String::isNotBlank),
        groups = groups,
        limits = limits,
        closures = legend.closures,
        closuresNote = legend.closuresNote.takeIf(String::isNotBlank),
        arbiterText = legend.arbiterText.takeIf(String::isNotBlank),
        arbiters = arbiterInfo.values.map {
            val contact = it.contact?.takeIf(String::isNotBlank)
            ArbiterUi(it.name, contact, contact?.let(::contactUri))
        },
        additionalInfo = additionalInformationText(legend),
    )
}

internal fun additionalInformationText(legend: Legend): String? = legend.freeText.takeIf(String::isNotBlank)

internal fun HitchLog.toLinkableChronicleUi(): LinkableChronicleUi = LinkableChronicleUi(
    id = id,
    name = name,
    subtitle = team?.takeIf(String::isNotBlank)
        ?: startDate?.let { dateFormat.format(it.toLocalDateTime(chronicleTimeZone).date) },
)

private fun minutesText(minutes: Int): String = "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"

private fun Instant.formatRaceDate(zone: TimeZone): String {
    val local = toLocalDateTime(zone)
    val date = formatDateLocale(local.date, includeWeekday = false)
    return "${local.hour.toString().padStart(2, '0')}:${local.minute.toString().padStart(2, '0')}, $date"
}


internal fun Participant.crewLabel(): String? {
    val names = members.sortedBy { it.role != MemberRole.LEADER }
        .map { it.name.trim() }
        .filter(String::isNotEmpty)
        .joinToString(" + ")
    return listOfNotNull(
        raceNumber?.let { "№ $it" },
        names.ifEmpty { null },
    ).joinToString(" · ").ifEmpty { null }
}
