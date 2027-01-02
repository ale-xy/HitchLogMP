package org.gmautostop.hitchlogmp.domain.model.race

import kotlin.time.Instant

/** Race time zone (docs/RACE_SERVICE_ARCHITECTURE.md §2 «Время»). */
const val RACE_TIME_ZONE = "Europe/Moscow"

enum class RaceKind { SOLO, PAIR, TEAM }

/**
 * Stored race status, changed by hand in the console: «Опубликовать» (DRAFT → PUBLISHED),
 * «Закрыть гонку» (PUBLISHED → CLOSED); a closed race can be reopened, never returned to DRAFT.
 * «Идёт» and «Судейство» are not stored — see [RacePhase] and effectiveStatus().
 */
enum class RaceStatus { DRAFT, PUBLISHED, CLOSED }

/** Status shown to people: stored [RaceStatus] plus the phases derived from time. */
enum class RacePhase { DRAFT, PUBLISHED, RUNNING, JUDGING, CLOSED, CANCELLING, CANCELLED }

/**
 * A race (`races/{raceId}`). [startAt] and [controlEndsAt] are moments: the start, and the end of
 * the control time for everyone (see controlEndsAt()); kept in sync when the legend is saved.
 *
 * [arbiters] are uids (for rules), added only by invite code; [arbiterInfo] — each arbiter's
 * public name and contact for applications (keys ⊆ [arbiters]); arbiters are public anyway.
 * The race document is readable by everyone when [publicPage] is on, so it holds nothing private:
 * participants' uids live in `races/{id}/members/{uid}` ([RaceMembership]), contacts in
 * participants/{id}/private/contact.
 */
data class Race(
    val id: String = "",
    val name: String = "",
    val kind: RaceKind = RaceKind.PAIR,
    val status: RaceStatus = RaceStatus.DRAFT,
    val timeZone: String = RACE_TIME_ZONE,
    val createdBy: String = "",
    val arbiters: List<String> = emptyList(),
    val arbiterInfo: Map<String, ArbiterInfo> = emptyMap(),
    val publicPage: Boolean = false,
    val startAt: Instant? = null,
    val controlEndsAt: Instant? = null,
    /** When the participant list was last published to publicParticipants; null — never. */
    val participantsPublishedAt: Instant? = null,
    val legend: Legend = Legend(),
    /** True while the race is being deleted; hides it from lists until cleanup finishes. */
    val deleting: Boolean = false,
    /** Server commit time after all chronicle snapshots are ready. */
    val chroniclesPublishedAt: Instant? = null,
    val cancellation: RaceCancellation? = null,
) {
    val displayNumber: Int? get() = displayNumberFromName(name)
    val publicArbiters: List<ArbiterInfo> get() = arbiters.mapNotNull { arbiterInfo[it] }

    fun isManager(uid: String): Boolean = uid == createdBy || uid in arbiters
    fun isArbiter(uid: String): Boolean = uid in arbiters
}

enum class RaceCancellation { IN_PROGRESS, COMPLETED }

private val raceNumberPattern = Regex("[0-9]+")

/** The first standalone positive integer in the name, including a number prefixed by №. */
internal fun displayNumberFromName(name: String): Int? = raceNumberPattern.findAll(name).firstNotNullOfOrNull { match ->
    val previous = name.getOrNull(match.range.first - 1)
    val next = name.getOrNull(match.range.last + 1)
    match.value.toIntOrNull()?.takeIf { it > 0 && previous?.isLetterOrDigit() != true && next?.isLetterOrDigit() != true }
}

/**
 * Membership of a linked account in a race (`races/{raceId}/members/{uid}`): written by the race's
 * managers together with the link by invite code; read by that account and the managers.
 * Gives the participant access to the race, its legend and the published list; «Мои гонки».
 */
data class RaceMembership(
    val uid: String,
    val raceId: String,
    val participantId: String,
    /** Participant's public race number, copied here for the race list without reading crews. */
    val raceNumber: Int? = null,
)

/** A race plus the current member's number for the low-read-cost "My races" list. */
data class MyRace(val race: Race, val participantNumber: Int?)

/**
 * Public card of an arbiter, shown wherever the race is visible (public page, participants in the
 * app): [name] (initially the name from the invite code) and an optional [contact] for
 * applications — free text: «+7 911 …», «@nick в Telegram», a link. Written by the race's managers.
 * Not the crew's phone (participants/{id}/private/contact, managers only).
 */
data class ArbiterInfo(
    val name: String = "",
    val contact: String? = null,
)

/**
 * Structured legend (§4). The start moment is [Race.startAt].
 * [controlTimeMinutes] — КВП for a mixed pair (coefficient 1.0); male/female pairs via
 * coefficients 0.9 / 1.05 (see [CrewCategory.coefficient]).
 */
data class Legend(
    val freeText: String = "",
    val startPlace: String = "",
    /** Start type (dropdown, currently only "Беговой"). */
    val startType: String = "",
    /** Start coordinates (latitude, longitude). */
    val startCoords: String = "",
    val restMinutes: Int? = null,
    val restParts: Int? = null,
    val controlTimeMinutes: Int? = null,
    /** СБ — safety deadline. */
    val safetyDeadline: Instant? = null,
    /** Sections closed for driving (walking allowed). */
    val closures: List<String> = emptyList(),
    /** Note about closures. */
    val closuresNote: String = "",
    /** Legacy text retained in stored legends. Arbiter details come from the race settings. */
    val arbiterText: String = "",
    val mapUrl: String? = null,
    /** Path of the GPX/KML file in Storage (task 2.10). */
    val mapFile: String? = null,
)
