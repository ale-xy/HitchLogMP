package org.gmautostop.hitchlogmp.domain.race

import org.gmautostop.hitchlogmp.data.race.FirestorePublicRace
import org.gmautostop.hitchlogmp.domain.logic.buildPublicRaceSnapshot
import org.gmautostop.hitchlogmp.domain.model.race.ArbiterInfo
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.CrewCategory
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.model.race.Legend
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceKind
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

class PublicRaceSnapshotTest {

    private val now = Instant.parse("2026-04-20T10:00:00Z")
    private val published = Instant.parse("2026-04-19T10:00:00Z")

    private val race = Race(
        id = "r1",
        number = 186,
        name = "186 соревнования Гильдии",
        kind = RaceKind.PAIR,
        status = RaceStatus.PUBLISHED,
        createdBy = "org-uid",
        arbiters = listOf("arb2-uid", "arb1-uid", "no-card-uid"),
        arbiterInfo = mapOf(
            "arb1-uid" to ArbiterInfo("Первый", "@first"),
            "arb2-uid" to ArbiterInfo("Второй", null),
        ),
        publicPage = true,
        startAt = Instant.parse("2026-05-01T07:00:00Z"),
        controlEndsAt = Instant.parse("2026-05-03T13:27:00Z"),
        participantsPublishedAt = published,
        legend = Legend(freeText = "Легенда", restMinutes = 540, restParts = 9, controlTimeMinutes = 2400),
    )

    private val checkpoints = listOf(
        Checkpoint("f", FINISH_CODE, null, "Финиш"),
        Checkpoint("2", "2", 2, "Тверь"),
        Checkpoint("1", "1", 1, "Тосно"),
    )

    private val participants = listOf(
        PublicParticipant("p2", 12, "Пётр", emptyList(), CrewCategory.MALE),
        PublicParticipant("p1", 3, "Иван", listOf("Мария"), CrewCategory.MIXED),
    )

    @Test
    fun `given non-public race then there is no snapshot`() {
        assertNull(buildPublicRaceSnapshot(race.copy(publicPage = false), checkpoints, participants, now))
    }

    @Test
    fun `given public race then snapshot has public fields, sorted legend and published list`() {
        val snapshot = assertNotNull(buildPublicRaceSnapshot(race, checkpoints, participants, now))
        assertEquals("r1", snapshot.raceId)
        assertEquals(186, snapshot.race.number)
        assertEquals(race.name, snapshot.race.name)
        assertEquals(RaceStatus.PUBLISHED, snapshot.race.status)
        assertEquals(race.startAt, snapshot.race.startAt)
        assertEquals(race.controlEndsAt, snapshot.race.controlEndsAt)
        assertEquals(race.legend, snapshot.race.legend)
        assertEquals(listOf("1", "2", FINISH_CODE), snapshot.checkpoints.map { it.code })
        assertEquals(listOf("p1", "p2"), snapshot.participants.map { it.id })
        assertEquals(now, snapshot.updatedAt)
    }

    @Test
    fun `arbiters are public cards in the race order, without uids`() {
        val snapshot = assertNotNull(buildPublicRaceSnapshot(race, checkpoints, participants, now))
        assertEquals(listOf(ArbiterInfo("Второй", null), ArbiterInfo("Первый", "@first")), snapshot.race.arbiters)
    }

    @Test
    fun `participants are shown only after the list is published`() {
        val snapshot = assertNotNull(
            buildPublicRaceSnapshot(race.copy(participantsPublishedAt = null), checkpoints, participants, now)
        )
        assertEquals(emptyList(), snapshot.participants)
    }

    @Test
    fun `stored snapshot carries no uids and round-trips`() {
        val snapshot = assertNotNull(buildPublicRaceSnapshot(race, checkpoints, participants, now))
        val stored = FirestorePublicRace(snapshot)
        val text = stored.toString()
        for (uid in listOf("org-uid", "arb1-uid", "arb2-uid", "no-card-uid")) {
            assertFalse(text.contains(uid), uid)
        }
        assertEquals(snapshot, stored.toSnapshot())
    }
}
