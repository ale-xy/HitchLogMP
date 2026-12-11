package org.gmautostop.hitchlogmp.domain.race

import org.gmautostop.hitchlogmp.domain.logic.keepLinkedAccounts
import org.gmautostop.hitchlogmp.domain.model.race.CrewMember
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.Sex
import kotlin.test.Test
import kotlin.test.assertEquals

class ParticipantAccountsTest {

    private val leader = CrewMember(MemberRole.LEADER, "Иван", Sex.M, uid = null)
    private val follower = CrewMember(MemberRole.FOLLOWER, "Мария", Sex.F, uid = null)

    @Test
    fun `a new participant gets no accounts, whatever the input says`() {
        val edited = Participant(id = "p1", members = listOf(leader.copy(uid = "intruder"), follower))
        assertEquals(emptyList(), keepLinkedAccounts(edited, stored = null).memberUids)
    }

    @Test
    fun `a stale copy keeps an account linked meanwhile`() {
        // the console loaded the crew before the follower was linked by another arbiter
        val stored = Participant(id = "p1", raceNumber = 7, members = listOf(leader.copy(uid = "u1"), follower.copy(uid = "u2")))
        val stale = Participant(id = "p1", raceNumber = 8, members = listOf(leader.copy(uid = "u1", name = "Иван П."), follower))

        val result = keepLinkedAccounts(stale, stored)

        assertEquals(listOf("u1", "u2"), result.memberUids)
        assertEquals(8, result.raceNumber)
        assertEquals("Иван П.", result.members[0].name)
    }

    @Test
    fun `accounts are not changed by editing uids`() {
        val stored = Participant(id = "p1", members = listOf(leader.copy(uid = "u1"), follower))
        val edited = stored.copy(members = listOf(leader.copy(uid = null), follower.copy(uid = "u9")))
        assertEquals(listOf("u1"), keepLinkedAccounts(edited, stored).memberUids)
    }

    @Test
    fun `a member removed from the end drops its account`() {
        val stored = Participant(id = "p1", members = listOf(leader.copy(uid = "u1"), follower.copy(uid = "u2")))
        val edited = stored.copy(members = listOf(leader))
        assertEquals(listOf("u1"), keepLinkedAccounts(edited, stored).memberUids)
    }
}
