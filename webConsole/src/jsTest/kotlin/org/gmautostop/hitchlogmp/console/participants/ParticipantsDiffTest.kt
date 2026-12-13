package org.gmautostop.hitchlogmp.console.participants

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import org.gmautostop.hitchlogmp.domain.model.race.ChronicleMode
import org.gmautostop.hitchlogmp.domain.model.race.CrewCategory
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.Sex
import org.gmautostop.hitchlogmp.domain.model.race.toPublic
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.console.races.ConsoleError
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class ParticipantsDiffTest {

    private val zone = TimeZone.of("Europe/Moscow")
    private val baseInstant = Instant.parse("2026-01-01T12:00:00Z")

    private fun makeRace(participantsPublishedAt: Instant? = null): Race {
        return Race(
            id = "race1",
            number = 1,
            name = "Test Race",
            startAt = baseInstant + 1.days,
            createdBy = "user1",
            controlEndsAt = baseInstant + 2.days,
            timeZone = "Europe/Moscow",
            participantsPublishedAt = participantsPublishedAt,
        )
    }

    private fun makeParticipant(id: String, number: Int, memberIds: List<String> = listOf("m1")): Participant {
        return Participant(
            id = id,
            raceNumber = number,
            members = memberIds.mapIndexed { index, uid ->
                org.gmautostop.hitchlogmp.domain.model.race.CrewMember(
                    id = uid,
                    role = if (index == 0) MemberRole.LEADER else MemberRole.FOLLOWER,
                    name = "Member ${index + 1}",
                    sex = Sex.M,
                    uid = uid,
                )
            },
            chronicleMode = ChronicleMode.APP,
        )
    }

    private fun makePublicParticipant(id: String, number: Int): PublicParticipant {
        return PublicParticipant(
            id = id,
            raceNumber = number,
            leaderName = "Member 1",
            followerNames = emptyList(),
            category = CrewCategory.MALE,
        )
    }

    @Test
    fun `hasParticipantsChanged returns false for identical lists`() {
        val participants = listOf(makeParticipant("p1", 1))
        val published = listOf(makePublicParticipant("p1", 1))

        assertFalse(hasParticipantsChanged(participants, published))
    }

    @Test
    fun `hasParticipantsChanged returns true when sizes differ`() {
        val participants = listOf(makeParticipant("p1", 1), makeParticipant("p2", 2))
        val published = listOf(makePublicParticipant("p1", 1))

        assertTrue(hasParticipantsChanged(participants, published))
    }

    @Test
    fun `hasParticipantsChanged returns true when participant id differs`() {
        val participants = listOf(makeParticipant("p1", 1))
        val published = listOf(makePublicParticipant("p2", 1))

        assertTrue(hasParticipantsChanged(participants, published))
    }

    @Test
    fun `hasParticipantsChanged returns true when race number differs`() {
        val participants = listOf(makeParticipant("p1", 1))
        val published = listOf(makePublicParticipant("p1", 2))

        assertTrue(hasParticipantsChanged(participants, published))
    }

    @Test
    fun `hasParticipantsChanged returns true when a public member name changes`() {
        val participant = makeParticipant("p1", 1).copy(
            members = makeParticipant("p1", 1).members.map { it.copy(name = "Updated name") },
        )
        val published = listOf(makePublicParticipant("p1", 1))
        assertTrue(hasParticipantsChanged(listOf(participant), published))
    }

    @Test
    fun `hasParticipantsChanged returns true for empty current and non-empty published`() {
        val participants = emptyList<Participant>()
        val published = listOf(makePublicParticipant("p1", 1))

        assertTrue(hasParticipantsChanged(participants, published))
    }

    @Test
    fun `hasParticipantsChanged returns true for non-empty current and empty published`() {
        val participants = listOf(makeParticipant("p1", 1))
        val published = emptyList<PublicParticipant>()

        assertTrue(hasParticipantsChanged(participants, published))
    }

    @Test
    fun `formatPublishedAt returns formatted time`() {
        val race = makeRace(baseInstant)
        val formatted = formatPublishedAt(race)
        assertEquals("01.01.2026 в 15:00", formatted)
    }

    @Test
    fun `formatPublishedAt returns null when not published`() {
        val race = makeRace(null)
        val formatted = formatPublishedAt(race)
        assertEquals(null, formatted)
    }

    @Test
    fun `computeParticipantsContent returns Empty when no participants`() {
        val race = makeRace()
        val content = computeParticipantsContent(race, emptyList(), emptyList())
        assertTrue(content is ParticipantsContent.Empty)
    }

    @Test
    fun `computeParticipantsContent preserves loading and repository failures`() {
        assertEquals(ParticipantsContent.Loading, computeParticipantsContent(
            makeRace(), Response.Loading(), Response.Success(emptyList()),
        ))
        assertEquals(
            ParticipantsContent.Error(ConsoleError.PermissionDenied),
            computeParticipantsContent(
                makeRace(),
                Response.Failure(org.gmautostop.hitchlogmp.domain.AppError.NetworkError("Missing or insufficient permissions.")),
                Response.Success(emptyList()),
            ),
        )
        assertEquals(
            ParticipantsContent.Error(ConsoleError.NotFound),
            computeParticipantsContent(
                makeRace(), Response.Success(emptyList()), Response.Failure(org.gmautostop.hitchlogmp.domain.AppError.NotFound),
            ),
        )
    }

    @Test
    fun `successful empty published list allows publishing loaded participants`() {
        val content = computeParticipantsContent(
            makeRace(), Response.Success(listOf(makeParticipant("p1", 1))), Response.Success(emptyList()),
        ) as ParticipantsContent.Loaded
        assertTrue(content.canPublish)
    }

    @Test
    fun `computeParticipantsContent returns Loaded with canPublish true when never published`() {
        val race = makeRace()
        val participants = listOf(makeParticipant("p1", 1))
        val content = computeParticipantsContent(race, participants, emptyList()) as ParticipantsContent.Loaded

        assertEquals(1, content.rows.size)
        assertEquals(null, content.participantsPublishedAt)
        assertTrue(content.canPublish)
    }

    @Test
    fun `computeParticipantsContent returns Loaded with canPublish false when unchanged`() {
        val race = makeRace(baseInstant)
        val participants = listOf(makeParticipant("p1", 1))
        val published = listOf(makePublicParticipant("p1", 1))
        val content = computeParticipantsContent(race, participants, published) as ParticipantsContent.Loaded

        assertEquals(1, content.rows.size)
        assertEquals("01.01.2026 в 15:00", content.participantsPublishedAt)
        assertFalse(content.canPublish)
    }

    @Test
    fun `computeParticipantsContent returns Loaded with canPublish true when changed`() {
        val race = makeRace(baseInstant)
        val participants = listOf(makeParticipant("p1", 1))
        val published = listOf(makePublicParticipant("p1", 2)) // different number
        val content = computeParticipantsContent(race, participants, published) as ParticipantsContent.Loaded

        assertEquals(1, content.rows.size)
        assertEquals("01.01.2026 в 15:00", content.participantsPublishedAt)
        assertTrue(content.canPublish)
    }

    @Test
    fun `validateCrewNumber rejects invalid and duplicate numbers but permits unchanged number`() {
        val participants = listOf(makeParticipant("p1", 1), makeParticipant("p2", 2))
        assertEquals(org.gmautostop.hitchlogmp.console.Strings.invalidCrewNumber, validateCrewNumber("0", participants))
        assertEquals(org.gmautostop.hitchlogmp.console.Strings.crewNumberTaken, validateCrewNumber(" 2 ", participants))
        assertEquals(null, validateCrewNumber("1", participants, participantId = "p1"))
    }

    @Test
    fun `link errors are translated to clear console messages`() {
        assertEquals(ConsoleError.Other(org.gmautostop.hitchlogmp.console.Strings.accountAlreadyLinkedToRace), AppError.AlreadyExists.toParticipantLinkError())
        assertEquals(ConsoleError.Other(org.gmautostop.hitchlogmp.console.Strings.accountCannotBeLinked), AppError.AccountRequired.toParticipantLinkError())
        assertEquals(ConsoleError.Other(org.gmautostop.hitchlogmp.console.Strings.accountAlreadyLinkedToRace), AppError.NetworkError("Account is already linked to this race").toParticipantLinkError())
        assertEquals(ConsoleError.Other(org.gmautostop.hitchlogmp.console.Strings.inviteCodeUnavailable), AppError.NotFound.toParticipantLinkError())
        assertEquals(ConsoleError.PermissionDenied, AppError.NetworkError("Missing or insufficient permissions").toParticipantLinkError())
    }

    @Test
    fun `triple crew keeps both followers in row and published representation`() {
        val triple = Participant(
            id = "p3",
            raceNumber = 3,
            members = listOf(
                org.gmautostop.hitchlogmp.domain.model.race.CrewMember(id = "l", role = MemberRole.LEADER, name = "Leader", sex = Sex.M),
                org.gmautostop.hitchlogmp.domain.model.race.CrewMember(id = "f1", role = MemberRole.FOLLOWER, name = "Follower 1", sex = Sex.F),
                org.gmautostop.hitchlogmp.domain.model.race.CrewMember(id = "f2", role = MemberRole.FOLLOWER, name = "Follower 2", sex = Sex.M),
            ),
            chronicleMode = ChronicleMode.APP,
        )
        assertEquals(1, triple.toRow().additionalFollowers.size)
        assertEquals(listOf("Follower 1", "Follower 2"), triple.toPublic().followerNames)
        assertEquals(CrewCategory.MIXED, triple.category)
    }
}
