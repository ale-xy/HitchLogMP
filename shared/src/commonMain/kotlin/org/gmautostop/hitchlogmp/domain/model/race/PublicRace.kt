package org.gmautostop.hitchlogmp.domain.model.race

import kotlin.time.Instant

/**
 * Snapshot of a race for the public page (`publicRaces/{raceId}`): one document, 1 read per view,
 * readable without sign-in. Written by the console while [Race.publicPage] is on; the race itself
 * and its subcollections are never public. Only public data: no uids, phones, invite codes.
 */
data class PublicRaceSnapshot(
    val raceId: String,
    val race: PublicRaceInfo,
    val checkpoints: List<Checkpoint> = emptyList(),
    /** The published participant list; empty until it is published. */
    val participants: List<PublicParticipant> = emptyList(),
    val updatedAt: Instant,
)

/** Public fields of a race. Arbiters — their public cards, without uids. */
data class PublicRaceInfo(
    val name: String = "",
    val kind: RaceKind = RaceKind.PAIR,
    val status: RaceStatus = RaceStatus.DRAFT,
    val timeZone: String = RACE_TIME_ZONE,
    val startAt: Instant? = null,
    val controlEndsAt: Instant? = null,
    val participantsPublishedAt: Instant? = null,
    val legend: Legend = Legend(),
    val arbiters: List<ArbiterInfo> = emptyList(),
) {
    val displayNumber: Int? get() = displayNumberFromName(name)
}
