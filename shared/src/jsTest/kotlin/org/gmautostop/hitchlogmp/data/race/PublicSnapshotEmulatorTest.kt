package org.gmautostop.hitchlogmp.data.race

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.gmautostop.hitchlogmp.domain.model.race.ArbiterInfo
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * publicRaces/{raceId} on the emulator: every write that changes what the public page shows rewrites
 * the snapshot in the same batch (or deletes it when publicPage is off); a refused write changes
 * neither the race nor the snapshot.
 */
class PublicSnapshotEmulatorTest {

    @Test
    fun parallelCheckpointWritesKeepBothChangesInThePublicSnapshot() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val arbiter = user("arb")
        val raceId = organizer.createRace(publicPage = true)
        organizer.addArbiter(raceId, arbiter)

        coroutineScope {
            listOf(
                async { organizer.races.saveCheckpoint(raceId, Checkpoint(code = "A", group = 1, description = "Тверь")).success() },
                async { arbiter.races.saveCheckpoint(raceId, Checkpoint(code = "B", group = 2, description = "Тула")).success() },
            ).awaitAll()
        }

        val snapshot = assertNotNull(storedPublicRace(raceId))
        assertEquals(setOf("A", "B"), snapshot.checkpoints.map { it.code }.toSet())
        assertEquals(3, admin.document("races/$raceId").get().data<FirestoreRace>().snapshotVersion)
    }

    @Test
    fun expiredParticipantPublishLeaseCanBeTakenOverByAnotherManager() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val arbiter = user("arb")
        val raceId = organizer.createRace(publicPage = true)
        organizer.addArbiter(raceId, arbiter)
        val participantId = organizer.createParticipant(raceId, pair(1))

        admin.document("races/$raceId").updateFields {
            "participantsPublishOwner" to organizer.uid
            "participantsPublishLeaseUntil" to (Clock.System.now() + 30.seconds).toFirestoreTimestamp()
        }
        assertTrue(arbiter.races.publishParticipants(raceId).failure().toString().contains("publishing"))
        assertNull(storedPublicRace(raceId)!!.participants.firstOrNull { it.id == participantId })

        admin.document("races/$raceId").updateFields {
            "participantsPublishLeaseUntil" to (Clock.System.now() - 1.seconds).toFirestoreTimestamp()
        }
        arbiter.races.publishParticipants(raceId).success()

        assertEquals(listOf(participantId), storedPublicRace(raceId)!!.participants.map { it.id })
        val raceDto = admin.document("races/$raceId").get().data<FirestoreRace>()
        assertNull(raceDto.participantsPublishOwner)
        assertNull(raceDto.participantsPublishLeaseUntil)
    }

    @Test
    fun turningPublicPageOnAndOffWritesAndDeletesTheSnapshot() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val reader = user("reader")
        val raceId = organizer.createRace(name = "Закрытая")
        assertNull(storedPublicRace(raceId))

        val race = storedRace(raceId)
        organizer.races.updateRace(race.copy(name = "Открытая", publicPage = true)).success()

        val snapshot = assertNotNull(storedPublicRace(raceId))
        assertEquals(raceId, snapshot.raceId)
        assertEquals("Открытая", snapshot.race.name)
        // Anyone reads it: a signed-in stranger (and the page itself without sign-in).
        val seen = reader.races.observePublicRace(raceId).first { it is Response.Success }
        assertEquals("Открытая", (seen as Response.Success).data!!.race.name)

        organizer.races.updateRace(storedRace(raceId).copy(publicPage = false)).success()
        assertNull(storedPublicRace(raceId))
        assertEquals(false, storedRace(raceId).publicPage)
    }

    @Test
    fun checkpointsAndStatusGoToTheSnapshot() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val raceId = organizer.createRace(publicPage = true)

        val cp1 = organizer.races.saveCheckpoint(raceId, Checkpoint(code = "1", group = 1, description = "Тверь")).success()
        val cp2 = organizer.races.saveCheckpoint(raceId, Checkpoint(code = "2", group = 2, description = "Вышний Волочёк")).success()
        assertEquals(listOf("1", "2"), storedPublicRace(raceId)!!.checkpoints.map { it.code })

        organizer.races.saveCheckpoint(raceId, Checkpoint(id = cp1, code = "1", group = 1, description = "Тверь, пост ДПС")).success()
        assertEquals("Тверь, пост ДПС", storedPublicRace(raceId)!!.checkpoints.first { it.id == cp1 }.description)

        organizer.races.deleteCheckpoint(raceId, cp2).success()
        assertEquals(listOf(cp1), storedPublicRace(raceId)!!.checkpoints.map { it.id })

        organizer.races.setRaceStatus(raceId, RaceStatus.PUBLISHED).success()
        assertEquals(RaceStatus.PUBLISHED.name, storedPublicRace(raceId)!!.race.status)
    }

    @Test
    fun refusedWriteChangesNeitherRaceNorSnapshot() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val raceId = organizer.createRace(publicPage = true)
        organizer.races.setRaceStatus(raceId, RaceStatus.PUBLISHED).success()
        val before = storedPublicRace(raceId)!!

        // PUBLISHED → DRAFT is refused by the rules: the snapshot in the same batch is not written.
        assertTrue(organizer.races.setRaceStatus(raceId, RaceStatus.DRAFT).failure().isPermissionDenied())

        assertEquals(RaceStatus.PUBLISHED, storedRace(raceId).status)
        val after = storedPublicRace(raceId)!!
        assertEquals(RaceStatus.PUBLISHED.name, after.race.status)
        assertEquals(before.updatedAt, after.updatedAt)
    }

    @Test
    fun arbiterCardsFollowTheArbiters() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val arbiter = user("arb")
        val second = user("second")
        val raceId = organizer.createRace(publicPage = true)

        organizer.addArbiter(raceId, arbiter)
        organizer.addArbiter(raceId, second)
        // The card starts with the name of the invite code.
        assertEquals(listOf("arb", "second"), storedPublicRace(raceId)!!.race.arbiters.map { it.name })

        organizer.races.updateArbiterInfo(raceId, arbiter.uid, ArbiterInfo(name = "Пётр", contact = "@petr")).success()
        assertEquals(
            FirestoreArbiterInfo(name = "Пётр", contact = "@petr"),
            storedPublicRace(raceId)!!.race.arbiters.first(),
        )

        // Removed by the organizer: the card goes in the same batch.
        organizer.races.removeArbiter(raceId, arbiter.uid).success()
        assertEquals(listOf("second"), storedPublicRace(raceId)!!.race.arbiters.map { it.name })
        assertEquals(listOf(second.uid), storedRace(raceId).arbiters)
        assertNull(storedRace(raceId).arbiterInfo[arbiter.uid])

        // An arbiter removing themselves rewrites the snapshot without their card (manager before the batch).
        val raceRef = admin.document("races/$raceId")
        val before = raceRef.get().data<FirestoreRace>()
        second.races.removeArbiter(raceId, second.uid).success()
        assertEquals(emptyList(), storedPublicRace(raceId)!!.race.arbiters)
        val after = raceRef.get().data<FirestoreRace>()
        assertEquals(emptyList(), after.arbiters)
        assertTrue(after.arbiterInfo.isEmpty())
        assertEquals(before.snapshotVersion + 1, after.snapshotVersion)
    }

    @Test
    fun strangerCannotWriteTheSnapshot() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val stranger = user("stranger")
        val raceId = organizer.createRace(publicPage = true)
        organizer.races.publishPublicSnapshot(raceId).success()
        val before = storedPublicRace(raceId)!!

        // The stranger cannot even read the race to rebuild it from.
        assertTrue(stranger.races.publishPublicSnapshot(raceId).failure().isPermissionDenied())
        assertEquals(before.updatedAt, storedPublicRace(raceId)!!.updatedAt)
    }

    @Test
    fun publishParticipantsReplacesTheListAndTheSnapshot() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val raceId = organizer.createRace(publicPage = true)
        val p1 = organizer.createParticipant(raceId, pair(2, leader = "Иван"))
        val p2 = organizer.createParticipant(raceId, pair(1, leader = "Анна"))

        // Not published yet: no participants on the public page.
        organizer.races.publishPublicSnapshot(raceId).success()
        assertEquals(emptyList(), storedPublicRace(raceId)!!.participants)

        organizer.races.publishParticipants(raceId).success()
        val race = storedRace(raceId)
        assertNotNull(race.participantsPublishedAt)
        val snapshot = storedPublicRace(raceId)!!
        assertEquals(listOf("Анна", "Иван"), snapshot.participants.map { it.leaderName })
        assertEquals(race.participantsPublishedAt, snapshot.race.participantsPublishedAt?.toKotlinInstant())

        // A deleted crew leaves the list at the next publish.
        organizer.races.deleteParticipant(raceId, p1).success()
        organizer.races.publishParticipants(raceId).success()
        assertEquals(listOf(p2), storedPublicRace(raceId)!!.participants.map { it.id })
        assertEquals(1, count("races/$raceId/publicParticipants"))
    }
}
