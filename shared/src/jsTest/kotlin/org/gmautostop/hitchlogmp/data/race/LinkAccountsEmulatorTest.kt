package org.gmautostop.hitchlogmp.data.race

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.model.race.ParticipantContact
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * linkMemberByCode / unlinkMember on the emulator with the real rules: the transaction, the link
 * proof in the same commit, members/{uid} in sync, «one account — one crew member per race».
 */
class LinkAccountsEmulatorTest {

    @Test
    fun linkByCodeWritesParticipantMembershipAndProof() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val racer = user("racer")
        val raceId = organizer.createRace()
        val pid = organizer.createParticipant(raceId, pair(1))
        val leaderId = storedParticipant(raceId, pid)!!.memberId(0)

        // As typed: lower case, with the dash of InviteCode.format.
        organizer.races.linkMemberByCode(raceId, pid, leaderId, InviteCode.format(racer.code!!).lowercase()).success()

        val stored = storedParticipant(raceId, pid)!!
        assertEquals(racer.uid, stored.members[0].uid)
        assertNull(stored.members[1].uid)
        assertEquals(listOf(racer.uid), storedMemberUids(raceId, pid))
        assertEquals(FirestoreRaceMember(uid = racer.uid, raceId = raceId, participantId = pid, raceNumber = 1), storedMembership(raceId, racer.uid))
        val proof = storedLinkProof(raceId)
        assertEquals(FirestoreLinkProof(uid = racer.uid, code = racer.code), proof?.copy(createdAt = null))
        assertTrue(proof?.createdAt != null)

        // The linked account sees its crew and the race («Мои гонки»).
        assertEquals(pid, racer.races.observeMyParticipant(raceId).first { it is Response.Success && it.data != null }
            .let { (it as Response.Success).data!!.id })
        val myRaces = racer.races.observeMyRaces().first { it is Response.Success && it.data.isNotEmpty() }
        val myRace = (myRaces as Response.Success).data.single()
        assertEquals(1, myRace.participantNumber)
        assertEquals(listOf(raceId), (myRaces as Response.Success).data.map { it.race.id })
    }

    @Test
    fun legacyMembershipReadsNumberFromOwnCrewWithoutUpdatingMembership() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val racer = user("racer")
        val raceId = organizer.createRace()
        val pid = organizer.createParticipant(raceId, pair(3))
        val memberId = storedParticipant(raceId, pid)!!.memberId(0)
        organizer.races.linkMemberByCode(raceId, pid, memberId, racer.code!!).success()
        admin.document("races/$raceId/members/${racer.uid}").set(
            mapOf("uid" to racer.uid, "raceId" to raceId, "participantId" to pid)
        )

        racer.races.observeMyRaces().first { result ->
            result is Response.Success && result.data.singleOrNull()?.participantNumber == 3
        }
        assertNull(storedMembership(raceId, racer.uid)?.raceNumber)
    }

    @Test
    fun privateAccountNamesSurviveConcurrentPhoneEditsAndFollowLinkChanges() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val arbiter = user("arb")
        val racer = user("account")
        val other = user("other")
        val raceId = organizer.createRace()
        organizer.addArbiter(raceId, arbiter)
        val pair = pair(1)
        val pid = organizer.createParticipant(raceId, pair)
        val leaderId = storedParticipant(raceId, pid)!!.memberId(0)
        suspend fun readPrivate() = admin.document("races/$raceId/participants/$pid/private/contact")
            .get().data<FirestoreParticipantContact>().toContact()

        coroutineScope {
            val link = async { organizer.races.linkMemberByCode(raceId, pid, leaderId, racer.code!!).success() }
            val phone = async { arbiter.races.saveParticipantContact(raceId, pid, ParticipantContact("+123456789")).success() }
            link.await()
            phone.await()
        }
        assertEquals(pair.members.first().name, storedParticipant(raceId, pid)!!.members.first().name)
        assertEquals(ParticipantContact("+123456789", mapOf(racer.uid to racer.name)), readPrivate())
        organizer.races.saveParticipantContact(raceId, pid, ParticipantContact()).success()
        assertEquals(ParticipantContact(null, mapOf(racer.uid to racer.name)), readPrivate())
        organizer.races.linkMemberByCode(raceId, pid, leaderId, other.code!!).success()
        assertEquals(mapOf(other.uid to other.name), readPrivate().accountNames)
        organizer.races.unlinkMember(raceId, pid, leaderId).success()
        assertTrue(readPrivate().accountNames.isEmpty())
    }

    @Test
    fun arbiterLinksAndUnlinks() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val arbiter = user("arb")
        val racer = user("racer")
        val raceId = organizer.createRace()
        organizer.addArbiter(raceId, arbiter)
        val pid = arbiter.createParticipant(raceId, pair(1))
        val followerId = storedParticipant(raceId, pid)!!.memberId(1)

        arbiter.races.linkMemberByCode(raceId, pid, followerId, racer.code!!).success()
        assertEquals(listOf(racer.uid), storedMemberUids(raceId, pid))

        arbiter.races.unlinkMember(raceId, pid, followerId).success()
        val stored = storedParticipant(raceId, pid)!!
        assertTrue(stored.members.all { it.uid == null })
        assertEquals(emptyList(), storedMemberUids(raceId, pid))
        assertNull(storedMembership(raceId, racer.uid))

        // Unlinking an unlinked member changes nothing and succeeds.
        arbiter.races.unlinkMember(raceId, pid, followerId).success()
    }

    @Test
    fun oneAccountIsLinkedToOneCrewMemberPerRace() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val racer = user("racer")
        val raceId = organizer.createRace()
        val first = organizer.createParticipant(raceId, pair(1))
        val second = organizer.createParticipant(raceId, pair(2))
        val firstCrew = storedParticipant(raceId, first)!!
        val secondCrew = storedParticipant(raceId, second)!!

        organizer.races.linkMemberByCode(raceId, first, firstCrew.memberId(0), racer.code!!).success()

        // Another crew of the same race.
        val otherCrew = organizer.races.linkMemberByCode(raceId, second, secondCrew.memberId(0), racer.code).failure()
        assertTrue(otherCrew is AppError.NetworkError, "$otherCrew")
        assertEquals(emptyList(), storedMemberUids(raceId, second))
        // The partner's place in the same crew.
        organizer.races.linkMemberByCode(raceId, first, firstCrew.memberId(1), racer.code).failure()
        assertEquals(listOf(racer.uid), storedMemberUids(raceId, first))
        assertEquals(first, storedMembership(raceId, racer.uid)!!.participantId)

        // The same member again: nothing to do.
        organizer.races.linkMemberByCode(raceId, first, firstCrew.memberId(0), racer.code).success()

        // After an unlink the account can go to another crew.
        organizer.races.unlinkMember(raceId, first, firstCrew.memberId(0)).success()
        organizer.races.linkMemberByCode(raceId, second, secondCrew.memberId(0), racer.code).success()
        assertEquals(listOf(racer.uid), storedMemberUids(raceId, second))
        assertEquals(second, storedMembership(raceId, racer.uid)!!.participantId)
    }

    @Test
    fun arbiterAndParticipantRolesAreMutuallyExclusive() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val profile = user("profile")
        val code = profile.code!!
        val raceId = organizer.createRace()
        val crew = organizer.createParticipant(raceId, pair(1))
        val member = storedParticipant(raceId, crew)!!.memberId(0)

        organizer.races.linkMemberByCode(raceId, crew, member, code).success()
        assertEquals(
            AppError.RaceRoleConflict(AppError.RaceRoleConflict.Role.PARTICIPANT),
            organizer.races.addArbiterByCode(raceId, code).failure(),
        )
        organizer.races.unlinkMember(raceId, crew, member).success()
        organizer.races.addArbiterByCode(raceId, code).success()
        assertEquals(
            AppError.RaceRoleConflict(AppError.RaceRoleConflict.Role.ARBITER),
            organizer.races.linkMemberByCode(raceId, crew, member, code).failure(),
        )
    }

    @Test
    fun concurrentAssignmentsGrantOnlyOneRole() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val referee = user("judge")
        val profile = user("profile")
        val code = profile.code!!
        val raceId = organizer.createRace()
        val crew = organizer.createParticipant(raceId, pair(1))
        val member = storedParticipant(raceId, crew)!!.memberId(0)
        organizer.addArbiter(raceId, referee)

        coroutineScope {
            val asArbiter = async {
                organizer.races.addArbiterByCode(raceId, code).first { it !is Response.Loading }
            }
            val asParticipant = async {
                referee.races.linkMemberByCode(raceId, crew, member, code).first { it !is Response.Loading }
            }
            assertEquals(1, listOf(asArbiter.await(), asParticipant.await()).count { it is Response.Success })
        }
        assertTrue((profile.uid in storedRace(raceId).arbiters) xor (storedMembership(raceId, profile.uid) != null))
    }

    @Test
    fun oneAccountCanBeInCrewsOfDifferentRaces() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val racer = user("racer")
        val race1 = organizer.createRace("Первая")
        val race2 = organizer.createRace("Вторая")
        val p1 = organizer.createParticipant(race1, pair(1))
        val p2 = organizer.createParticipant(race2, pair(1))

        organizer.races.linkMemberByCode(race1, p1, storedParticipant(race1, p1)!!.memberId(0), racer.code!!).success()
        organizer.races.linkMemberByCode(race2, p2, storedParticipant(race2, p2)!!.memberId(0), racer.code).success()

        assertEquals(p1, storedMembership(race1, racer.uid)!!.participantId)
        assertEquals(p2, storedMembership(race2, racer.uid)!!.participantId)
    }

    @Test
    fun linkingAnotherAccountReplacesTheLinkedOne() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val old = user("old")
        val new = user("new")
        val raceId = organizer.createRace()
        val pid = organizer.createParticipant(raceId, pair(1))
        val leaderId = storedParticipant(raceId, pid)!!.memberId(0)

        organizer.races.linkMemberByCode(raceId, pid, leaderId, old.code!!).success()
        organizer.races.linkMemberByCode(raceId, pid, leaderId, new.code!!).success()

        assertEquals(new.uid, storedParticipant(raceId, pid)!!.members[0].uid)
        assertEquals(listOf(new.uid), storedMemberUids(raceId, pid))
        assertNull(storedMembership(raceId, old.uid))
        assertEquals(pid, storedMembership(raceId, new.uid)!!.participantId)
    }

    @Test
    fun twoArbitersLinkingTheSameAccountAtOnceOnlyOneWins() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val arbiter = user("arb")
        val racer = user("racer")
        val raceId = organizer.createRace()
        organizer.addArbiter(raceId, arbiter)
        val first = organizer.createParticipant(raceId, pair(1))
        val second = organizer.createParticipant(raceId, pair(2))
        val firstLeader = storedParticipant(raceId, first)!!.memberId(0)
        val secondLeader = storedParticipant(raceId, second)!!.memberId(0)

        val (a, b) = coroutineScope {
            val a = async { organizer.races.linkMemberByCode(raceId, first, firstLeader, racer.code!!).result() }
            val b = async { arbiter.races.linkMemberByCode(raceId, second, secondLeader, racer.code!!).result() }
            a.await() to b.await()
        }

        assertEquals(1, listOf(a, b).count { it is Response.Success }, "a=$a, b=$b")
        val winner = if (a is Response.Success) first else second
        val loser = if (winner == first) second else first
        assertEquals(listOf(racer.uid), storedMemberUids(raceId, winner))
        assertEquals(emptyList(), storedMemberUids(raceId, loser))
        assertEquals(winner, storedMembership(raceId, racer.uid)!!.participantId)
    }

    @Test
    fun unknownCodeIsNotFoundAndChangesNothing() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val raceId = organizer.createRace()
        val pid = organizer.createParticipant(raceId, pair(1))
        val leaderId = storedParticipant(raceId, pid)!!.memberId(0)

        // A valid code nobody has, and a malformed one.
        assertEquals(AppError.NotFound, organizer.races.linkMemberByCode(raceId, pid, leaderId, unusedCode()).failure())
        assertEquals(AppError.NotFound, organizer.races.linkMemberByCode(raceId, pid, leaderId, "not-a-code").failure())
        assertEquals(emptyList(), storedMemberUids(raceId, pid))
        assertNull(storedLinkProof(raceId))
    }

    @Test
    fun strangerCannotLinkOrUnlink() = raceEmulatorTest {
        val organizer = user("org", organizer = true)
        val stranger = user("stranger")
        val racer = user("racer")
        val raceId = organizer.createRace()
        val pid = organizer.createParticipant(raceId, pair(1))
        val leaderId = storedParticipant(raceId, pid)!!.memberId(0)

        assertTrue(stranger.races.linkMemberByCode(raceId, pid, leaderId, racer.code!!).failure().isPermissionDenied())
        assertEquals(emptyList(), storedMemberUids(raceId, pid))
        assertNull(storedMembership(raceId, racer.uid))

        organizer.races.linkMemberByCode(raceId, pid, leaderId, racer.code).success()
        assertTrue(stranger.races.unlinkMember(raceId, pid, leaderId).failure().isPermissionDenied())
        // A linked member is not a manager either.
        assertTrue(racer.races.unlinkMember(raceId, pid, leaderId).failure().isPermissionDenied())
        assertEquals(listOf(racer.uid), storedMemberUids(raceId, pid))
    }

    @Test
    fun accountWithoutCodeCannotBeAddedBehindTheRepository() = raceEmulatorTest {
        // The rules' side of linking: a manager writing a uid into memberUids without the proof is
        // refused, so only linkMemberByCode (code → proof in the same commit) can add accounts.
        val organizer = user("org", organizer = true)
        val racer = user("racer", withCode = false)
        val raceId = organizer.createRace()
        val pid = organizer.createParticipant(raceId, pair(1))
        val stored = storedParticipant(raceId, pid)!!
        val forged = stored.copy(members = stored.members.mapIndexed { i, m -> if (i == 0) m.copy(uid = racer.uid) else m })

        val error = runCatching {
            organizer.firestore.document("races/$raceId/participants/$pid").set(FirestoreParticipant(forged))
        }.exceptionOrNull()
        assertTrue(error != null && error.message.orEmpty().contains("permission", ignoreCase = true), "$error")
        assertEquals(emptyList(), storedMemberUids(raceId, pid))
    }

    private fun unusedCode(): String = InviteCode.generate()
}
