package org.gmautostop.hitchlogmp.domain.logic

import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.PublicRaceInfo
import org.gmautostop.hitchlogmp.domain.model.race.PublicRaceSnapshot
import org.gmautostop.hitchlogmp.domain.model.race.Race
import kotlin.time.Instant

/**
 * Builds the public page snapshot of [race], or null when the race is not public
 * ([Race.publicPage] off — the snapshot must then be deleted).
 *
 * - Arbiters: public cards in the order of [Race.arbiters], without uids; an arbiter without a
 *   card is skipped.
 * - Checkpoints: sorted like the legend ([sortCheckpoints]).
 * - Participants: the published list ([publishedParticipants], i.e. publicParticipants), only once
 *   it was published ([Race.participantsPublishedAt]); sorted by race number.
 * Never copies uids, createdBy, contacts or invite codes.
 */
fun buildPublicRaceSnapshot(
    race: Race,
    checkpoints: List<Checkpoint>,
    publishedParticipants: List<PublicParticipant>,
    now: Instant,
): PublicRaceSnapshot? {
    if (!race.publicPage) return null
    return PublicRaceSnapshot(
        raceId = race.id,
        race = PublicRaceInfo(
            number = race.number,
            name = race.name,
            kind = race.kind,
            status = race.status,
            timeZone = race.timeZone,
            startAt = race.startAt,
            controlEndsAt = race.controlEndsAt,
            participantsPublishedAt = race.participantsPublishedAt,
            legend = race.legend,
            arbiters = race.arbiters.mapNotNull { race.arbiterInfo[it] },
        ),
        checkpoints = sortCheckpoints(checkpoints),
        participants = if (race.participantsPublishedAt == null) emptyList() else sortPublicParticipants(publishedParticipants),
        updatedAt = now,
    )
}
