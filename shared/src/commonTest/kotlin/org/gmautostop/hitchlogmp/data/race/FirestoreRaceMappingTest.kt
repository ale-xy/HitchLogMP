package org.gmautostop.hitchlogmp.data.race

import org.gmautostop.hitchlogmp.domain.model.race.ArbiterInfo
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.ChronicleMode
import org.gmautostop.hitchlogmp.domain.model.race.CrewCategory
import org.gmautostop.hitchlogmp.domain.model.race.CrewMember
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.model.race.FinishMode
import org.gmautostop.hitchlogmp.domain.model.race.InviteCodeOwner
import org.gmautostop.hitchlogmp.domain.model.race.Legend
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.ParticipantContact
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceKind
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import org.gmautostop.hitchlogmp.domain.model.race.Sex
import org.gmautostop.hitchlogmp.domain.model.race.toPublic
import org.gmautostop.hitchlogmp.domain.logic.sortCheckpoints
import org.gmautostop.hitchlogmp.domain.logic.sortParticipants
import org.gmautostop.hitchlogmp.domain.logic.sortRaces
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class FirestoreRaceMappingTest {

    private val leader = CrewMember(MemberRole.LEADER, "Иван", Sex.M, uid = "u1", id = "m-lead")
    private val follower = CrewMember(MemberRole.FOLLOWER, "Мария", Sex.F, uid = null, id = "m-follow")

    @Test
    fun `race round-trips through the Firestore document`() {
        val race = Race(
            id = "r1",
            number = 186,
            name = "186 соревнования Гильдии",
            kind = RaceKind.PAIR,
            status = RaceStatus.PUBLISHED,
            createdBy = "org",
            arbiters = listOf("a1"),
            arbiterInfo = mapOf("a1" to ArbiterInfo("Арбитр", "@arbiter в Telegram")),
            publicPage = true,
            startAt = Instant.parse("2026-05-01T07:00:00Z"),
            controlEndsAt = Instant.parse("2026-05-03T09:00:00.5Z"),
            legend = Legend(
                freeText = "Обозначения",
                startPlace = "Москва",
                restMinutes = 540,
                restParts = 9,
                controlTimeMinutes = 2400,
                safetyDeadline = Instant.parse("2026-05-03T07:00:00Z"),
                closures = listOf("М-11 от Твери до Торжка"),
                mapUrl = "https://example.org/map",
            ),
        )
        assertEquals(race, FirestoreRace(race).toRace())
    }

    @Test
    fun `document id wins and unknown enum values fall back to defaults`() {
        val race = FirestoreRace(id = "old", kind = "RELAY", status = "RUNNING").toRace("r2")
        assertEquals("r2", race.id)
        assertEquals(RaceKind.PAIR, race.kind)
        assertEquals(RaceStatus.DRAFT, race.status)
    }

    @Test
    fun `arbiter card trims and drops an empty contact`() {
        assertEquals(FirestoreArbiterInfo("Арбитр", null), FirestoreArbiterInfo(ArbiterInfo(" Арбитр ", "  ")))
        assertEquals("+7 911", FirestoreArbiterInfo(ArbiterInfo("А", " +7 911 ")).contact)
    }

    @Test
    fun `participant stores derived memberUids and category`() {
        val participant = Participant(id = "p1", raceNumber = 7, members = listOf(leader, follower))
        val stored = FirestoreParticipant(participant)
        assertEquals(listOf("u1"), stored.memberUids)
        assertEquals(CrewCategory.MIXED.name, stored.category)
        assertEquals(participant, stored.toParticipant())
        assertEquals(ChronicleMode.APP, stored.toParticipant().chronicleMode)
    }

    @Test
    fun `empty uid in a stored member means not linked`() {
        val stored = FirestoreCrewMember(role = "FOLLOWER", name = "Мария", sex = "F", uid = "")
        assertNull(stored.toCrewMember(0).uid)
    }

    @Test
    fun `crew category follows members' sex`() {
        assertEquals(CrewCategory.MALE, Participant(members = listOf(leader, leader.copy(role = MemberRole.FOLLOWER))).category)
        assertEquals(CrewCategory.FEMALE, Participant(members = listOf(follower.copy(role = MemberRole.LEADER))).category)
        assertEquals(CrewCategory.MIXED, Participant(members = listOf(leader, follower)).category)
    }

    @Test
    fun `public participant has names and category but no uids`() {
        val public = Participant(id = "p1", raceNumber = 7, members = listOf(leader, follower)).toPublic()
        assertEquals(PublicParticipant("p1", 7, "Иван", listOf("Мария"), CrewCategory.MIXED), public)
        assertEquals(public, FirestorePublicParticipant(public).toPublicParticipant())
    }

    @Test
    fun `contact keeps only a non-blank phone`() {
        assertEquals(ParticipantContact("+7 900"), FirestoreParticipantContact(ParticipantContact(" +7 900 ")).toContact())
        assertEquals(ParticipantContact(null), FirestoreParticipantContact(ParticipantContact("  ")).toContact())
    }

    @Test
    fun `private account snapshots follow links and survive phone updates`() {
        val original = FirestoreParticipantContact(phone = "+1234")
        val linked = original.withLinkedAccounts(listOf("a"), InviteCodeOwner("a", "Account A"))
            .withLinkedAccounts(listOf("a", "b"), InviteCodeOwner("b", "Account B"))
        assertEquals("+1234", linked.phone)
        assertEquals(mapOf("a" to "Account A", "b" to "Account B"), linked.toContact().accountNames)
        val cleared = linked.withPhone(" +5678 ").withPhone(null)
        assertNull(cleared.phone)
        assertEquals(linked.accountNames, cleared.accountNames)
        val replaced = cleared.withLinkedAccounts(listOf("c", "b"), InviteCodeOwner("c", "Account C"))
        assertEquals(mapOf("c" to "Account C", "b" to "Account B"), replaced.accountNames)
        assertEquals(mapOf("c" to "Account C"), replaced.withLinkedAccounts(listOf("c")).accountNames)
        assertTrue(replaced.withLinkedAccounts(emptyList()).accountNames.isEmpty())
    }

    @Test
    fun `checkpoints round-trip and sort - ordered by group, floating, finish last`() {
        val finish = Checkpoint("f", FINISH_CODE, null, "Финиш", FinishMode.CONDITION, "59.95, 30.33")
        assertEquals(finish, FirestoreCheckpoint(finish).toCheckpoint())
        val list = listOf(
            finish,
            Checkpoint("a", "А", null),
            Checkpoint("2", "2", 2),
            Checkpoint("1b", "1Б", 1),
            Checkpoint("1a", "1А", 1),
        )
        assertEquals(listOf("1А", "1Б", "2", "А", FINISH_CODE), sortCheckpoints(list).map { it.code })
    }

    @Test
    fun `participants sort by race number, without number last`() {
        val list = listOf(
            Participant(id = "x", raceNumber = null, members = listOf(leader)),
            Participant(id = "b", raceNumber = 12, members = listOf(leader)),
            Participant(id = "a", raceNumber = 3, members = listOf(leader)),
        )
        assertEquals(listOf("a", "b", "x"), sortParticipants(list).map { it.id })
    }

    @Test
    fun `races sort - drafts without start first, then newest start`() {
        val list = listOf(
            Race(id = "old", startAt = Instant.parse("2025-05-01T07:00:00Z")),
            Race(id = "draft"),
            Race(id = "new", startAt = Instant.parse("2026-05-01T07:00:00Z")),
        )
        assertEquals(listOf("draft", "new", "old"), sortRaces(list).map { it.id })
    }

    @Test
    fun `membership document maps to the domain`() {
        assertEquals(
            org.gmautostop.hitchlogmp.domain.model.race.RaceMembership("u1", "r1", "p1"),
            FirestoreRaceMember(uid = "u1", raceId = "r1", participantId = "p1").toMembership(),
        )
        assertEquals(
            org.gmautostop.hitchlogmp.domain.model.race.RaceMembership("u1", "r1", "p1", raceNumber = 7),
            FirestoreRaceMember(uid = "u1", raceId = "r1", participantId = "p1", raceNumber = 7).toMembership(),
        )
    }

    @Test
    fun `crew members stored before ids existed get stable positional ids`() {
        val legacy = FirestoreParticipant(
            id = "p1",
            members = listOf(
                FirestoreCrewMember(role = "LEADER", name = "Иван", uid = "u1"),
                FirestoreCrewMember(role = "FOLLOWER", name = "Мария"),
            ),
        )
        assertEquals(listOf("m0", "m1"), legacy.toParticipant().members.map { it.id })
        // saved again, the ids are written and read back unchanged
        assertEquals(legacy.toParticipant(), FirestoreParticipant(legacy.toParticipant()).toParticipant())
    }

    // publicRaces/{raceId} is read by everyone; the rules cannot check list elements (no loops), so the
    // snapshot's own types must not have private fields at any depth.
    @Test
    fun `public snapshot document has no private fields`() {
        val names = mutableSetOf<String>()
        // By descriptor, not serialName: all list descriptors are named ArrayList.
        val visited = mutableSetOf<SerialDescriptor>()
        fun collect(descriptor: SerialDescriptor) {
            if (!visited.add(descriptor)) return
            for (i in 0 until descriptor.elementsCount) {
                names += descriptor.getElementName(i)
                collect(descriptor.getElementDescriptor(i))
            }
        }
        collect(FirestorePublicRace.serializer().descriptor)

        assertTrue("leaderName" in names && "freeText" in names, "descriptor walk reached nested types: $names")
        val forbidden = setOf("uid", "memberUids", "members", "phone", "inviteCode", "linkProof", "createdBy")
        assertEquals(emptySet(), names intersect forbidden)
    }
}
