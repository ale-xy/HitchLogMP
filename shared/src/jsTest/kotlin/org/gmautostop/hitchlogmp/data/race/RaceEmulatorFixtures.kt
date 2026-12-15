package org.gmautostop.hitchlogmp.data.race

import org.gmautostop.hitchlogmp.domain.model.race.CrewMember
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.Sex

// Common steps of the emulator tests: made through the repository (as the console does), checked
// with the admin app (rules bypassed) so a check never depends on who may read what.

internal fun pair(number: Int, leader: String = "Лидер $number", follower: String = "Ведомый $number") = Participant(
    raceNumber = number,
    members = listOf(
        CrewMember(role = MemberRole.LEADER, name = leader, sex = Sex.M),
        CrewMember(role = MemberRole.FOLLOWER, name = follower, sex = Sex.F),
    ),
)

/** A DRAFT race created by [creator] (an organizer). */
internal suspend fun TestUser.createRace(name: String = "Гонка", publicPage: Boolean = false): String =
    races.createRace(Race(name = name, publicPage = publicPage)).success()

internal suspend fun TestUser.addArbiter(raceId: String, arbiter: TestUser) =
    races.addArbiterByCode(raceId, arbiter.code!!).success()

internal suspend fun TestUser.createParticipant(raceId: String, participant: Participant): String =
    races.saveParticipant(raceId, participant).success()

internal suspend fun RaceWorld.storedRace(raceId: String): Race =
    admin.document("races/$raceId").get().data<FirestoreRace>().toRace(raceId)

internal suspend fun RaceWorld.storedParticipant(raceId: String, participantId: String): Participant? {
    val snapshot = admin.document("races/$raceId/participants/$participantId").get()
    return if (snapshot.exists) snapshot.data<FirestoreParticipant>().toParticipant(participantId) else null
}

/** The stored document's memberUids field as written (not derived from members). */
internal suspend fun RaceWorld.storedMemberUids(raceId: String, participantId: String): List<String> =
    admin.document("races/$raceId/participants/$participantId").get().data<FirestoreParticipant>().memberUids

internal suspend fun RaceWorld.storedMembership(raceId: String, uid: String): FirestoreRaceMember? {
    val snapshot = admin.document("races/$raceId/members/$uid").get()
    return if (snapshot.exists) snapshot.data<FirestoreRaceMember>() else null
}

internal suspend fun RaceWorld.storedLinkProof(raceId: String): FirestoreLinkProof? {
    val snapshot = admin.document("races/$raceId/private/linkProof").get()
    return if (snapshot.exists) snapshot.data<FirestoreLinkProof>() else null
}

internal suspend fun RaceWorld.storedPublicRace(raceId: String): FirestorePublicRace? {
    val snapshot = admin.document("publicRaces/$raceId").get()
    return if (snapshot.exists) snapshot.data<FirestorePublicRace>() else null
}

internal fun Participant.memberId(index: Int): String = members[index].id

internal data class LinkedCrew(
    val organizer: TestUser,
    val leader: TestUser,
    val partner: TestUser,
    val raceId: String,
    val participant: Participant,
)

internal suspend fun RaceWorld.linkedCrew(): LinkedCrew {
    val organizer = user("org", organizer = true)
    val leader = user("leader")
    val partner = user("partner")
    val raceId = organizer.createRace()
    val participantId = organizer.createParticipant(raceId, pair(12))
    val participant = checkNotNull(storedParticipant(raceId, participantId))
    organizer.races.linkMemberByCode(raceId, participantId, participant.memberId(0), checkNotNull(leader.code)).success()
    organizer.races.linkMemberByCode(raceId, participantId, participant.memberId(1), checkNotNull(partner.code)).success()
    return LinkedCrew(organizer, leader, partner, raceId, checkNotNull(storedParticipant(raceId, participantId)))
}
