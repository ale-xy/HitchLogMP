package org.gmautostop.hitchlogmp.domain.logic

import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.Race

/** Newest start first; races without a start (drafts) on top. */
fun sortRaces(races: List<Race>): List<Race> =
    races.sortedWith(compareByDescending<Race> { it.startAt == null }.thenByDescending { it.startAt })

/** Ordered checkpoints by group and code, then floating ones, the finish last. */
fun sortCheckpoints(checkpoints: List<Checkpoint>): List<Checkpoint> =
    checkpoints.sortedWith(
        compareBy<Checkpoint> { it.code == FINISH_CODE }
            .thenBy { it.group == null }
            .thenBy { it.group }
            .thenBy { it.code }
    )

/** By race number (participants without a number last), then by the leader's name. */
fun sortParticipants(participants: List<Participant>): List<Participant> =
    participants.sortedWith(
        compareBy<Participant, Int?>(nullsLast()) { it.raceNumber }.thenBy { it.leader?.name.orEmpty() }
    )

/** Published list: by race number (without a number last), then by the leader's name. */
fun sortPublicParticipants(participants: List<PublicParticipant>): List<PublicParticipant> =
    participants.sortedWith(
        compareBy<PublicParticipant, Int?>(nullsLast()) { it.raceNumber }.thenBy { it.leaderName }
    )
