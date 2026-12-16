package org.gmautostop.hitchlogmp.data.race

import dev.gitlive.firebase.firestore.WriteBatch
import org.gmautostop.hitchlogmp.domain.model.race.CrewMember
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * publishParticipants on the emulator: the list in chunks of ≤ 500 writes (stale entries deleted,
 * every crew set), then participantsPublishedAt with the public snapshot in the last batch.
 */
class PublishParticipantsEmulatorTest {

    @Test
    fun publishesMoreThanOneBatchAndDropsStaleEntries() = raceEmulatorTest(timeoutMs = 210_000L) {
        val organizer = user("org", organizer = true)
        val raceId = organizer.createRace()
        seedCrews(raceId, 520)
        // Entries of crews deleted since the last publish.
        seed((0 until 5).map { i ->
            { b: WriteBatch -> b.set(admin.document("races/$raceId/publicParticipants/gone$i"), FirestorePublicParticipant(PublicParticipant(id = "gone$i"))) }
        })

        organizer.races.publishParticipants(raceId).success()

        assertEquals(520, count("races/$raceId/publicParticipants"))
        assertFalse(exists("races/$raceId/publicParticipants/gone0"))
        assertEquals("Лидер 519", admin.document("races/$raceId/publicParticipants/p519").get()
            .data<FirestorePublicParticipant>().leaderName)
        assertNotNull(storedRace(raceId).participantsPublishedAt)
        // publicPage is off: no snapshot.
        assertNull(storedPublicRace(raceId))
    }

    @Test
    fun publishesAFullRaceToThePublicPage() = raceEmulatorTest(timeoutMs = 210_000L) {
        val organizer = user("org", organizer = true)
        val raceId = organizer.createRace(publicPage = true)
        // 300 crews: the most the snapshot holds (rules: participants.size() <= 300).
        seedCrews(raceId, 300)

        organizer.races.publishParticipants(raceId).success()

        assertEquals(300, count("races/$raceId/publicParticipants"))
        val snapshot = storedPublicRace(raceId)!!
        assertEquals(300, snapshot.participants.size)
        assertEquals((1..300).toList(), snapshot.participants.map { it.raceNumber })
        assertNotNull(snapshot.race.participantsPublishedAt)
    }

    private suspend fun RaceWorld.seedCrews(raceId: String, crews: Int) {
        seed((0 until crews).map { i ->
            val p = Participant(
                id = "p$i",
                raceNumber = i + 1,
                members = listOf(
                    CrewMember(role = MemberRole.LEADER, name = "Лидер $i", id = "p$i-lead"),
                    CrewMember(role = MemberRole.FOLLOWER, name = "Ведомый $i", id = "p$i-follow"),
                ),
            )
            val write: (WriteBatch) -> WriteBatch = { b -> b.set(admin.document("races/$raceId/participants/${p.id}"), FirestoreParticipant(p)) }
            write
        })
    }
}
