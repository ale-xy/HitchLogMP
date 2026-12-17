package org.gmautostop.hitchlogmp.data.race

import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Race chronicle writes complete only when the Firestore emulator confirms them. */
class RaceChronicleEmulatorTest {
    @Test
    fun memberCreatesAndAttachesChroniclesWithRaceZoneAndCrewMembership() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val racer = user("racer")
        val raceId = organizer.createRace(name = "Санкт-Петербург — Казань")
        val participantId = organizer.createParticipant(raceId, pair(12))
        val member = storedParticipant(raceId, participantId)!!.memberId(0)
        organizer.races.linkMemberByCode(raceId, participantId, member, racer.code!!).success()

        val race = Race(id = raceId, name = "Санкт-Петербург — Казань")
        val participant = racer.races.observeMyParticipant(raceId).first { it is Response.Success && it.data != null }
            .let { (it as Response.Success).data!! }
        val createdId = racer.races.createRaceLog(race, participant, "186 соревнования Гильдии").success()
        val created = admin.document("logs/$createdId").get().data<HitchLog>()
        val reservation = admin.document("races/$raceId/participants/$participantId/raceChronicle/reservation")
            .get().data<Map<String, String>>()

        assertEquals(raceId, created.raceId)
        assertEquals(participantId, created.participantId)
        assertEquals(listOf(racer.uid), created.memberUids)
        assertEquals("Europe/Moscow", created.timeZone)
        assertEquals(mapOf("logId" to createdId, "participantId" to participantId), reservation)

        val duplicate = racer.races.createRaceLog(race, participant, "Вторая хроника").first {
            it !is Response.Loading
        }
        assertTrue(duplicate is Response.Failure, "A second chronicle reservation for one crew must fail")

        suspend fun deleteChronicleAndReleaseReservation(logId: String) {
            racer.firestore.batch()
                .delete(racer.firestore.document("logs/$logId"))
                .delete(racer.firestore.document("races/$raceId/participants/$participantId/raceChronicle/reservation"))
                .commit()
        }

        deleteChronicleAndReleaseReservation(createdId)
        val recreatedId = racer.races.createRaceLog(race, participant, "После удаления").success()
        assertNotEquals(createdId, recreatedId)
        deleteChronicleAndReleaseReservation(recreatedId)

        val personalId = "personal-${racer.uid}"
        admin.document("logs/$personalId").set(HitchLog(id = personalId, userId = racer.uid, name = "Личная хроника"))
        racer.races.attachLogToRace(personalId, race, participant).success()
        val attached = admin.document("logs/$personalId").get().data<HitchLog>()
        assertEquals(raceId, attached.raceId)
        assertEquals(participantId, attached.participantId)
        assertEquals(listOf(racer.uid), attached.memberUids)
        assertEquals("Europe/Moscow", attached.timeZone)
        assertNotEquals(createdId, personalId)
    }

    @Test
    fun serverRuleRejectionAfterUnlinkReachesTheCaller() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val racer = user("racer")
        val raceId = organizer.createRace()
        val participantId = organizer.createParticipant(raceId, pair(12))
        val participantDoc = storedParticipant(raceId, participantId)!!
        organizer.races.linkMemberByCode(raceId, participantId, participantDoc.memberId(0), racer.code!!).success()
        val staleParticipant = racer.races.observeMyParticipant(raceId)
            .first { it is Response.Success && it.data != null }
            .let { (it as Response.Success).data!! }

        // Close the participant watch before revoking access. Otherwise the JS SDK can
        // race the pending unlisten with a permission denial and poison its async queue.
        racer.firestore.disableNetwork()
        try {
            organizer.races.unlinkMember(raceId, participantId, participantDoc.memberId(0)).success()
        } finally {
            racer.firestore.enableNetwork()
        }
        val error = racer.races.createRaceLog(Race(id = raceId, name = "Гонка"), staleParticipant).failure()

        assertTrue(error.isPermissionDenied(), "$error")
    }

    @Test
    fun replacingTheCreatorReturnsTheSameChronicleToPersonalUse() = raceEmulatorTest {
        val crew = linkedCrew()
        val replacement = user("replacement")
        val race = storedRace(crew.raceId)
        val id = crew.leader.races.createRaceLog(race, crew.participant, "Оригинал").success()
        val reference = admin.document("logs/$id")
        val reordered = crew.participant.copy(members = crew.participant.members.reversed())
        crew.organizer.races.saveParticipant(race.id, reordered).success()
        val original = reference.get(Source.SERVER).data<HitchLog>()
        assertEquals(reordered.memberUids, original.memberUids)
        val leaderSlot = crew.participant.members.first { it.uid == crew.leader.uid }

        crew.organizer.races.linkMemberByCode(race.id, crew.participant.id, leaderSlot.id, replacement.code!!).success()

        val returned = reference.get(Source.SERVER)
        assertEquals(original.copy(raceId = "", participantId = null, memberUids = emptyList(), chronicleReservationId = null),
            returned.data<HitchLog>())
        assertTrue(returned.get<Timestamp>("sharingResetAt").seconds > 0)
        val updated = storedParticipant(race.id, crew.participant.id)!!
        assertEquals(setOf(replacement.uid, crew.partner.uid), updated.memberUids.toSet())
        val reservation = admin.document("races/${race.id}/participants/${crew.participant.id}/raceChronicle/reservation")
        assertTrue(!reservation.get(Source.SERVER).exists)
    }

    @Test
    fun concurrentCreateAndAttachResolveToOneChronicleForBothCrewMembers() = raceEmulatorTest {
        val crew = linkedCrew()
        val race = storedRace(crew.raceId)
        val personalId = "personal-${crew.partner.uid}"
        admin.document("logs/$personalId").set(HitchLog(id = personalId, userId = crew.partner.uid))
        val (created, attached) = coroutineScope {
            val create = async { crew.leader.races.createRaceLog(race, crew.participant).result() }
            val attach = async { crew.partner.races.attachLogToRace(personalId, race, crew.participant).result() }
            create.await() to attach.await()
        }
        assertTrue((created is Response.Success) xor (attached is Response.Success))
        val reservation = admin.document("races/${crew.raceId}/participants/${crew.participant.id}/raceChronicle/reservation")
            .get().data<Map<String, String>>()
        val logId = if (created is Response.Success) created.data else personalId
        assertEquals(logId, reservation.getValue("logId"))
        // Test the server state, since the losing device may still be reconciling its local view.
        val stored = admin.document("logs/$logId").get(Source.SERVER).data<HitchLog>()
        assertEquals(setOf(crew.leader.uid, crew.partner.uid), stored.memberUids.toSet())
        val members = listOf(crew.leader, crew.partner)
        // Chrome shares its connection pool across all Firebase apps in this test.
        admin.disableNetwork()
        crew.organizer.firestore.disableNetwork()
        for (member in members) member.firestore.disableNetwork()
        for (member in members) {
            member.firestore.enableNetwork()
            try {
                val visible = member.firestore.collection("logs").where { "memberUids" contains member.uid }.get(Source.SERVER)
                assertEquals(listOf(logId), visible.documents.map { it.id }, member.name)
            } finally {
                member.firestore.disableNetwork()
            }
        }
    }
}
