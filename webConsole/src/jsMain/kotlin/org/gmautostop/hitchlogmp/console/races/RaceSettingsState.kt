package org.gmautostop.hitchlogmp.console.races

import org.gmautostop.hitchlogmp.domain.logic.canCancelRace
import org.gmautostop.hitchlogmp.domain.logic.canDeleteRace
import org.gmautostop.hitchlogmp.domain.logic.effectiveStatus
import org.gmautostop.hitchlogmp.domain.logic.zone
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import kotlin.time.Instant

// Settings of a race (design: RaceSettings, phone: m-RaceSettings), as pure data for the screen.

enum class StepState { DONE, CURRENT, UPCOMING }

/** Note under an upcoming step: when it will happen automatically (in the race's zone). */
sealed interface StepNote {
    /** «старт 16.05 в 9:00» under «Идёт». */
    data class Start(val day: String, val time: String) : StepNote

    /** «конец КВП: 17.05 в 21:00» under «Судейство». */
    data class ControlEnd(val day: String, val time: String) : StepNote
}

data class StatusStep(val phase: RacePhase, val state: StepState, val note: StepNote?)

/** The status button of the settings: only the transitions the design shows. */
enum class StatusAction(val target: RaceStatus) {
    /** «Опубликовать» — from a draft. */
    PUBLISH(RaceStatus.PUBLISHED),

    /** «Закрыть гонку» — in «Судейство». */
    CLOSE(RaceStatus.CLOSED),
}

/** What the legend still lacks for publishing («Заполните в легенде: …»). */
enum class LegendItem { START, FINISH, CONTROL_TIME, SAFETY_DEADLINE }

data class ArbiterRow(
    val uid: String,
    val name: String,
    /** Two letters for the avatar. */
    val initials: String,
    val contact: String,
)

data class RaceSettingsView(
    val raceId: String,
    val canAddSelfAsArbiter: Boolean,
    val number: Int?,
    val name: String,
    /** Start date for the race's header in the menu, `dd.MM.yyyy`; null — not set. */
    val startDate: String?,
    val phase: RacePhase,
    val steps: List<StatusStep>,
    /** Null — no status button in this phase. */
    val action: StatusAction?,
    /** Non-empty only for a draft: publishing is blocked until the legend has these. */
    val missing: List<LegendItem>,
    val publicPage: Boolean,
    val canEditSettings: Boolean,
    val canEnablePublicPage: Boolean,
    val arbiters: List<ArbiterRow>,
    /** «Удалить черновик гонки»: the creator, and only while it is a draft. */
    val canDelete: Boolean,
    val canCancel: Boolean,
    val deleting: Boolean,
)

private val stepPhases = listOf(RacePhase.DRAFT, RacePhase.PUBLISHED, RacePhase.RUNNING, RacePhase.JUDGING, RacePhase.CLOSED)

/** A null checkpoint list means the finish has not been verified yet. */
fun Race.toSettingsView(checkpoints: List<Checkpoint>?, uid: String, now: Instant): RaceSettingsView {
    val zone = zone()
    val phase = effectiveStatus(this, now)
    val lifecyclePhase = phase in setOf(RacePhase.CANCELLING, RacePhase.CANCELLED)
    val canEdit = !lifecyclePhase && !deleting
    val phases = if (lifecyclePhase) listOf(phase) else stepPhases
    val current = phases.indexOf(phase)
    val steps = phases.mapIndexed { index, stepPhase ->
        val state = when {
            index < current -> StepState.DONE
            index == current -> StepState.CURRENT
            else -> StepState.UPCOMING
        }
        val note = if (state != StepState.UPCOMING) null else when (stepPhase) {
            RacePhase.RUNNING -> startAt?.let { StepNote.Start(it.formatDayMonth(zone), it.formatShortTime(zone)) }
            RacePhase.JUDGING -> controlEndsAt?.let { StepNote.ControlEnd(it.formatDayMonth(zone), it.formatShortTime(zone)) }
            else -> null
        }
        StatusStep(stepPhase, state, note)
    }
    val missingLegend = missingForPublish(checkpoints)
    val canPublish = checkpoints != null && missingLegend.isEmpty()
    val action = when {
        !canEdit -> null
        phase == RacePhase.DRAFT && canPublish -> StatusAction.PUBLISH
        phase == RacePhase.JUDGING -> StatusAction.CLOSE
        else -> null
    }
    return RaceSettingsView(
        raceId = id,
        canAddSelfAsArbiter = createdBy == uid && !isArbiter(uid),
        number = displayNumber,
        name = name.trim(),
        startDate = startAt?.formatDate(zone),
        phase = phase,
        steps = steps,
        action = action,
        missing = if (canEdit && status == RaceStatus.DRAFT) missingLegend else emptyList(),
        publicPage = publicPage,
        canEditSettings = canEdit,
        canEnablePublicPage = canPublish && canEdit,
        arbiters = arbiters.map { arbiterUid ->
            val info = arbiterInfo[arbiterUid]
            val name = info?.name?.trim().orEmpty()
            ArbiterRow(uid = arbiterUid, name = name, initials = initialsOf(name), contact = info?.contact.orEmpty())
        },
        canDelete = canDeleteRace(this, uid),
        canCancel = canCancelRace(this, uid),
        deleting = deleting,
    )
}

fun Race.missingForPublish(checkpoints: List<Checkpoint>?): List<LegendItem> = buildList {
    if (startAt == null) add(LegendItem.START)
    if (checkpoints != null && checkpoints.none { it.code == FINISH_CODE }) add(LegendItem.FINISH)
    if (legend.controlTimeMinutes == null) add(LegendItem.CONTROL_TIME)
    if (legend.safetyDeadline == null) add(LegendItem.SAFETY_DEADLINE)
}

/** «Алексей Кричун» → «АК», «Егор» → «Е», empty → «?». */
fun initialsOf(name: String): String =
    name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
