package org.gmautostop.hitchlogmp.data.race

import org.gmautostop.hitchlogmp.domain.model.race.CrewMember
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.ParticipantContact
import org.gmautostop.hitchlogmp.domain.model.race.Sex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * saveParticipant / deleteParticipant on the emulator: accounts follow CrewMember.id and come from the
 * stored document (keepLinkedAccounts in the transaction), never from the saved copy.
 */
class SaveParticipantEmulatorTest {

    @Test
    fun newParticipantGetsIdsAndNoAccounts() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val racer = user("racer")
        val raceId = organizer.createRace()

        // A uid in the input is ignored: accounts are added only by code.
        val input = pair(7).let { p -> p.copy(members = p.members.mapIndexed { i, m -> if (i == 0) m.copy(uid = racer.uid) else m }) }
        val pid = organizer.createParticipant(raceId, input)

        val stored = storedParticipant(raceId, pid)!!
        assertEquals(7, stored.raceNumber)
        assertTrue(stored.members.all { it.id.isNotBlank() })
        assertNotEquals(stored.memberId(0), stored.memberId(1))
        assertTrue(stored.members.all { it.uid == null })
        assertEquals(emptyList(), storedMemberUids(raceId, pid))
        assertNull(storedMembership(raceId, racer.uid))
    }

    @Test
    fun staleCopyKeepsAnAccountLinkedMeanwhile() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val arbiter = user("arb")
        val racer = user("racer")
        val raceId = organizer.createRace()
        organizer.addArbiter(raceId, arbiter)
        val pid = organizer.createParticipant(raceId, pair(1))
        // The organizer's console holds this copy (no accounts)...
        val staleCopy = storedParticipant(raceId, pid)!!

        // ...while the arbiter links the follower.
        arbiter.races.linkMemberByCode(raceId, pid, staleCopy.memberId(1), racer.code!!).success()

        // The organizer saves the stale copy with a renamed leader and a new number.
        val edited = staleCopy.copy(
            raceNumber = 11,
            members = staleCopy.members.mapIndexed { i, m -> if (i == 0) m.copy(name = "Новое имя") else m },
        )
        organizer.races.saveParticipant(raceId, edited).success()

        val stored = storedParticipant(raceId, pid)!!
        assertEquals(11, stored.raceNumber)
        assertEquals("Новое имя", stored.members[0].name)
        assertEquals(racer.uid, stored.members[1].uid)
        assertEquals(listOf(racer.uid), storedMemberUids(raceId, pid))
        assertEquals(pid, storedMembership(raceId, racer.uid)!!.participantId)
        assertEquals(11, storedMembership(raceId, racer.uid)!!.raceNumber)
    }

    @Test
    fun staleCopyDoesNotRestoreAnAccountUnlinkedMeanwhile() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val arbiter = user("arb")
        val racer = user("racer")
        val raceId = organizer.createRace()
        organizer.addArbiter(raceId, arbiter)
        val pid = organizer.createParticipant(raceId, pair(1))
        val leaderId = storedParticipant(raceId, pid)!!.memberId(0)
        organizer.races.linkMemberByCode(raceId, pid, leaderId, racer.code!!).success()
        // The organizer's copy still shows the account...
        val staleCopy = storedParticipant(raceId, pid)!!
        assertEquals(racer.uid, staleCopy.members[0].uid)

        // ...which the arbiter unlinks.
        arbiter.races.unlinkMember(raceId, pid, leaderId).success()

        // Saving the stale copy succeeds (no uid is added, so no proof is needed) and keeps it unlinked.
        organizer.races.saveParticipant(raceId, staleCopy.copy(raceNumber = 2)).success()

        val stored = storedParticipant(raceId, pid)!!
        assertEquals(2, stored.raceNumber)
        assertTrue(stored.members.all { it.uid == null })
        assertEquals(emptyList(), storedMemberUids(raceId, pid))
        assertNull(storedMembership(raceId, racer.uid))
    }

    @Test
    fun changingNumberDoesNotOverwriteMembershipOfAnotherCrew() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val racer = user("racer")
        val raceId = organizer.createRace()
        val editedId = organizer.createParticipant(raceId, pair(1))
        val actualId = organizer.createParticipant(raceId, pair(2))
        organizer.races.linkMemberByCode(raceId, actualId, storedParticipant(raceId, actualId)!!.memberId(0), racer.code!!).success()

        // Simulate a corrupted/overlapping participant snapshot; saving its number must not change
        // a membership document whose participantId points at another crew.
        val edited = storedParticipant(raceId, editedId)!!.let { p ->
            p.copy(members = p.members.mapIndexed { index, member -> if (index == 0) member.copy(uid = racer.uid) else member })
        }
        admin.document("races/$raceId/participants/$editedId").set(FirestoreParticipant(edited))
        organizer.races.saveParticipant(raceId, edited.copy(raceNumber = 10)).success()

        val membership = storedMembership(raceId, racer.uid)!!
        assertEquals(actualId, membership.participantId)
        assertEquals(2, membership.raceNumber)
    }

    @Test
    fun accountsFollowMemberIdsWhenMembersAreReordered() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val leaderAccount = user("lead")
        val raceId = organizer.createRace()
        val pid = organizer.createParticipant(raceId, pair(1, leader = "Иван", follower = "Мария"))
        val before = storedParticipant(raceId, pid)!!
        organizer.races.linkMemberByCode(raceId, pid, before.memberId(0), leaderAccount.code!!).success()

        // Swap roles and order: Мария leads now, Иван follows (copy without uids, as the console sends).
        val swapped = before.copy(
            members = listOf(
                before.members[1].copy(role = MemberRole.LEADER, uid = null),
                before.members[0].copy(role = MemberRole.FOLLOWER, uid = null),
            ),
        )
        organizer.races.saveParticipant(raceId, swapped).success()

        val stored = storedParticipant(raceId, pid)!!
        assertEquals(listOf("Мария", "Иван"), stored.members.map { it.name })
        assertNull(stored.members[0].uid)
        assertEquals(leaderAccount.uid, stored.members[1].uid)
        assertEquals(listOf(leaderAccount.uid), storedMemberUids(raceId, pid))
    }

    @Test
    fun removingALinkedMemberUnlinksTheAccount() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val follower = user("follower")
        val raceId = organizer.createRace()
        val pid = organizer.createParticipant(raceId, pair(1))
        val before = storedParticipant(raceId, pid)!!
        organizer.races.linkMemberByCode(raceId, pid, before.memberId(1), follower.code!!).success()

        // The follower is replaced by a new person (no id yet): the account goes with the removed member.
        val replaced = before.copy(members = listOf(before.members[0], CrewMember(MemberRole.FOLLOWER, "Новый", Sex.M)))
        organizer.races.saveParticipant(raceId, replaced).success()

        val stored = storedParticipant(raceId, pid)!!
        assertEquals("Новый", stored.members[1].name)
        assertFalse(stored.memberId(1) == before.memberId(1))
        assertTrue(stored.members.all { it.uid == null })
        assertEquals(emptyList(), storedMemberUids(raceId, pid))
        assertNull(storedMembership(raceId, follower.uid))
    }

    @Test
    fun deleteParticipantRemovesItsDocumentsAndMemberships() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val racer = user("racer")
        val raceId = organizer.createRace()
        val pid = organizer.createParticipant(raceId, pair(1))
        val other = organizer.createParticipant(raceId, pair(2))
        organizer.races.linkMemberByCode(raceId, pid, storedParticipant(raceId, pid)!!.memberId(0), racer.code!!).success()
        organizer.races.saveParticipantContact(raceId, pid, ParticipantContact(phone = "+7 900 000-00-00")).success()
        organizer.races.publishParticipants(raceId).success()
        assertTrue(exists("races/$raceId/publicParticipants/$pid"))

        organizer.races.deleteParticipant(raceId, pid).success()

        assertNull(storedParticipant(raceId, pid))
        assertFalse(exists("races/$raceId/participants/$pid/private/contact"))
        assertFalse(exists("races/$raceId/publicParticipants/$pid"))
        assertNull(storedMembership(raceId, racer.uid))
        // The other crew is untouched.
        assertTrue(exists("races/$raceId/participants/$other"))
        assertTrue(exists("races/$raceId/publicParticipants/$other"))
    }

    @Test
    fun strangerAndMemberCannotSaveParticipants() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val stranger = user("stranger")
        val racer = user("racer")
        val raceId = organizer.createRace()
        val pid = organizer.createParticipant(raceId, pair(1))
        organizer.races.linkMemberByCode(raceId, pid, storedParticipant(raceId, pid)!!.memberId(0), racer.code!!).success()
        val stored = storedParticipant(raceId, pid)!!

        assertTrue(stranger.races.saveParticipant(raceId, pair(5)).failure().isPermissionDenied())
        assertTrue(racer.races.saveParticipant(raceId, stored.copy(raceNumber = 99)).failure().isPermissionDenied())
        assertTrue(racer.races.deleteParticipant(raceId, pid).failure().isPermissionDenied())
        assertEquals(1, storedParticipant(raceId, pid)!!.raceNumber)
        assertEquals(1, count("races/$raceId/participants"))
    }
}
