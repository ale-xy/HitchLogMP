package org.gmautostop.hitchlogmp.data.race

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

        val race = Race(id = raceId, number = 186, name = "Санкт-Петербург — Казань")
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

        organizer.races.unlinkMember(raceId, participantId, participantDoc.memberId(0)).success()
        val error = racer.races.createRaceLog(Race(id = raceId, name = "Гонка"), staleParticipant).failure()

        assertTrue(error.isPermissionDenied(), "$error")
    }
}
