package org.gmautostop.hitchlogmp.domain.race

import org.gmautostop.hitchlogmp.domain.logic.keepLinkedAccounts
import org.gmautostop.hitchlogmp.domain.logic.withMemberIds
import org.gmautostop.hitchlogmp.domain.model.race.CrewMember
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.Sex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ParticipantAccountsTest {

    private val a = CrewMember(MemberRole.LEADER, "Иван", Sex.M, id = "a")
    private val b = CrewMember(MemberRole.FOLLOWER, "Мария", Sex.F, id = "b")
    private val c = CrewMember(MemberRole.FOLLOWER, "Пётр", Sex.M, id = "c")

    // A team crew [A(u1), B(u2), C(u3)]
    private val stored = Participant(id = "p1", members = listOf(a.copy(uid = "u1"), b.copy(uid = "u2"), c.copy(uid = "u3")))

    private fun Participant.uidsByName() = members.associate { it.name to it.uid }

    @Test
    fun `a new participant gets no accounts, whatever the input says`() {
        val edited = Participant(id = "p1", members = listOf(a.copy(uid = "intruder"), b))
        assertEquals(emptyList(), keepLinkedAccounts(edited, stored = null).memberUids)
    }

    @Test
    fun `a stale copy keeps an account linked meanwhile`() {
        // the console loaded the crew before B and C were linked by another arbiter
        val stale = Participant(id = "p1", raceNumber = 8, members = listOf(a.copy(uid = "u1", name = "Иван П."), b, c))

        val result = keepLinkedAccounts(stale, stored)

        assertEquals(listOf("u1", "u2", "u3"), result.memberUids)
        assertEquals(8, result.raceNumber)
        assertEquals("Иван П.", result.members[0].name)
    }

    @Test
    fun `accounts are not changed by editing uids`() {
        val edited = stored.copy(members = listOf(a.copy(uid = null), b.copy(uid = "u9"), c))
        assertEquals(listOf("u1", "u2", "u3"), keepLinkedAccounts(edited, stored).memberUids)
    }

    @Test
    fun `removing a member from the middle or the start keeps the others' accounts`() {
        val withoutB = keepLinkedAccounts(stored.copy(members = listOf(a, c)), stored)
        assertEquals(mapOf("Иван" to "u1", "Пётр" to "u3"), withoutB.uidsByName())

        val withoutA = keepLinkedAccounts(stored.copy(members = listOf(b, c)), stored)
        assertEquals(mapOf("Мария" to "u2", "Пётр" to "u3"), withoutA.uidsByName())
    }

    @Test
    fun `reordering members keeps each account with its person`() {
        val reordered = keepLinkedAccounts(stored.copy(members = listOf(c, a.copy(role = MemberRole.FOLLOWER), b)), stored)
        assertEquals(mapOf("Пётр" to "u3", "Иван" to "u1", "Мария" to "u2"), reordered.uidsByName())
    }

    @Test
    fun `a new member gets no account`() {
        val d = CrewMember(MemberRole.FOLLOWER, "Ольга", Sex.F, uid = "u1", id = "d")
        val result = keepLinkedAccounts(stored.copy(members = listOf(a, d)), stored)
        assertEquals(mapOf("Иван" to "u1", "Ольга" to null), result.uidsByName())
    }

    @Test
    fun `members without an id get one, duplicate ids are rejected`() {
        var next = 0
        val withIds = Participant(id = "p1", members = listOf(a, b.copy(id = ""), c.copy(id = ""))).withMemberIds { "new${next++}" }
        assertEquals(listOf("a", "new0", "new1"), withIds.members.map { it.id })

        assertFailsWith<IllegalArgumentException> {
            Participant(id = "p1", members = listOf(a, b.copy(id = "a"))).withMemberIds { "x" }
        }
    }
}
