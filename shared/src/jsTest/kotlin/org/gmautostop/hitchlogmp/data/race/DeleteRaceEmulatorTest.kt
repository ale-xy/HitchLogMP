package org.gmautostop.hitchlogmp.data.race

import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.CrewMember
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.ParticipantContact
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import org.gmautostop.hitchlogmp.domain.model.race.toPublic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * deleteRace on the emulator: only the creator and only a DRAFT (canDeleteRace, checked before any
 * write), subcollections in chunks of ≤ 500 writes, the race document last.
 */
class DeleteRaceEmulatorTest {

    @Test
    fun creatorDeletesAFullDraftRaceInChunks() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val racer = user("racer")
        val raceId = organizer.createRace(publicPage = true)
        // A full race: 300 crews (each with a contact and a published entry) and 100 checkpoints —
        // over 1000 deletes, i.e. three batches.
        seedFullRace(raceId, crews = 300, checkpoints = 100)
        // A real link (members/{uid} + private/linkProof) and the public snapshot.
        val linked = storedParticipant(raceId, "p0")!!
        organizer.races.linkMemberByCode(raceId, "p0", linked.memberId(0), racer.code!!).success()
        organizer.races.publishPublicSnapshot(raceId).success()
        assertNotNull(storedPublicRace(raceId))
        assertNotNull(storedLinkProof(raceId))

        organizer.races.deleteRace(raceId).success()

        assertFalse(exists("races/$raceId"))
        assertFalse(exists("publicRaces/$raceId"))
        assertFalse(exists("races/$raceId/private/linkProof"))
        for (sub in listOf("participants", "publicParticipants", "checkpoints", "members")) {
            assertEquals(0, count("races/$raceId/$sub"), sub)
        }
        assertFalse(exists("races/$raceId/participants/p0/private/contact"))
        assertFalse(exists("races/$raceId/participants/p299/private/contact"))
    }

    @Test
    fun arbiterCannotDeleteTheRace() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val arbiter = user("arb")
        val raceId = organizer.createRace()
        organizer.addArbiter(raceId, arbiter)
        seedFullRace(raceId, crews = 3, checkpoints = 2)

        arbiter.races.deleteRace(raceId).failure()

        // Refused before any write: nothing of the race is gone.
        assertTrue(exists("races/$raceId"))
        assertEquals(3, count("races/$raceId/participants"))
        assertEquals(3, count("races/$raceId/publicParticipants"))
        assertEquals(2, count("races/$raceId/checkpoints"))
        assertTrue(exists("races/$raceId/participants/p0/private/contact"))
        assertNotNull(storedLinkProof(raceId))
    }

    @Test
    fun publishedRaceIsNotDeleted() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val raceId = organizer.createRace(publicPage = true)
        seedFullRace(raceId, crews = 3, checkpoints = 2)
        organizer.races.setRaceStatus(raceId, RaceStatus.PUBLISHED).success()

        organizer.races.deleteRace(raceId).failure()

        assertTrue(exists("races/$raceId"))
        assertNotNull(storedPublicRace(raceId))
        assertEquals(3, count("races/$raceId/participants"))
        assertEquals(2, count("races/$raceId/checkpoints"))
    }

    @Test
    fun strangerCannotDeleteTheRace() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val stranger = user("stranger", organizer = true)
        val raceId = organizer.createRace()
        seedFullRace(raceId, crews = 1, checkpoints = 1)

        stranger.races.deleteRace(raceId).failure()

        assertTrue(exists("races/$raceId"))
        assertEquals(1, count("races/$raceId/participants"))
    }

    /**
     * Crews p0..p{n-1} with contacts and published entries, checkpoints, a stored link proof — with
     * the rules bypassed (one by one through the repository would take minutes).
     */
    private suspend fun RaceWorld.seedFullRace(raceId: String, crews: Int, checkpoints: Int) {
        val participants = (0 until crews).map { i ->
            Participant(
                id = "p$i",
                raceNumber = i + 1,
                members = listOf(
                    CrewMember(role = MemberRole.LEADER, name = "Лидер $i", id = "p$i-lead"),
                    CrewMember(role = MemberRole.FOLLOWER, name = "Ведомый $i", id = "p$i-follow"),
                ),
            )
        }
        seed(buildList {
            participants.forEach { p ->
                add { b -> b.set(admin.document("races/$raceId/participants/${p.id}"), FirestoreParticipant(p)) }
                add { b ->
                    b.set(admin.document("races/$raceId/participants/${p.id}/private/contact"),
                        FirestoreParticipantContact(ParticipantContact(phone = "+7 900 ${p.raceNumber}")))
                }
                add { b -> b.set(admin.document("races/$raceId/publicParticipants/${p.id}"), FirestorePublicParticipant(p.toPublic())) }
            }
            (0 until checkpoints).forEach { i ->
                add { b -> b.set(admin.document("races/$raceId/checkpoints/cp$i"), FirestoreCheckpoint(Checkpoint(code = "${i + 1}", group = i + 1))) }
            }
            add { b -> b.set(admin.document("races/$raceId/private/linkProof"), FirestoreLinkProof(uid = "someone", code = "AAAAAAAA")) }
        })
    }
}
