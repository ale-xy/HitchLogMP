package org.gmautostop.hitchlogmp.ui.races

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import org.gmautostop.hitchlogmp.loadTimeZoneDatabase
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.race.*
import org.gmautostop.hitchlogmp.ui.components.UiText
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.ui.ViewState

class RacesMappingTest {
    init { loadTimeZoneDatabase() }

    private val now = Instant.parse("2026-01-01T00:00:00Z")

    @Test fun additionalInformationPreservesLineBreaks() {
        val text = "Первый абзац\n\nВторая строка"
        assertEquals(text, additionalInformationText(Legend(freeText = text)))
    }

    @Test fun blankAdditionalInformationIsOmitted() {
        assertEquals(null, additionalInformationText(Legend(freeText = "  \n  ")))
    }

    @Test fun `empty membership list maps to visible empty state`() {
        val state = mapMyRaces(Response.Success(emptyList()), now)
        val value = assertIs<ViewState.Show<MyRacesState>>(state).value
        assertEquals(MyRacesState(), value)
    }

    @Test fun `repository error maps to error state`() {
        val error = AppError.NetworkError("offline")
        assertEquals(error, assertIs<ViewState.Error>(mapMyRaces(Response.Failure(error), now)).error)
    }

    @Test fun `race list is grouped using effective status`() {
        val race = Race(id = "r", startAt = now, status = RaceStatus.PUBLISHED)
        val state = assertIs<ViewState.Show<MyRacesState>>(mapMyRaces(Response.Success(listOf(MyRace(race, 7))), now)).value
        assertEquals(RacePhase.RUNNING, state.upcoming.single().phase)
        assertEquals(7, state.upcoming.single().participantNumber)
    }

    @Test fun `legacy member without cached number remains numberless`() {
        val state = assertIs<ViewState.Show<MyRacesState>>(mapMyRaces(Response.Success(listOf(MyRace(Race(id = "r"), null))), now)).value
        assertEquals(null, state.upcoming.single().participantNumber)
    }

    @Test fun `lost membership response becomes recoverable detail error`() {
        val error = AppError.NotFound
        val state = mapRaceDetail(
            Response.Failure(error), Response.Failure(error), Response.Failure(error), Response.Failure(error), now,
        )
        assertEquals(error, assertIs<ViewState.Error>(state).error)
    }

    private fun detail(race: Race, checkpoints: List<Checkpoint> = emptyList()): RaceDetailState {
        val result = mapRaceDetail(
            Response.Success(race), Response.Success(null), Response.Success(checkpoints), Response.Success(emptyList()), now,
        )
        return assertIs<ViewState.Show<RaceDetailState>>(result).value
    }

    @Test fun startCoordinatesAloneAreVisible() {
        val legend = detail(Race(legend = Legend(startCoords = "55.75, 37.62"))).legend
        assertFalse(legend.isEmpty)
        assertTrue(legend.hasStart)
        assertEquals(listOf("55.75, 37.62"), legend.startDetails)
    }

    @Test fun checkpointCoordinatesSurviveSortingAndGrouping() {
        val finish = Checkpoint(code = FINISH_CODE, coordinates = "55.80, 37.61")
        val first = Checkpoint(code = "1", coordinates = "55.75, 37.62")
        val floating = Checkpoint(code = "А", coordinates = "55.79, 37.60")
        val groups = detail(Race(), listOf(finish, floating, first)).legend.groups
        assertEquals(listOf(first, floating, finish), groups.flatMap { it.points })
        assertTrue(groups[1].isFloating)
        assertTrue(groups.last().isFinish)
    }

    @Test fun restIncludesDurationAndParts() {
        val legend = detail(Race(legend = Legend(restMinutes = 540, restParts = 9))).legend
        assertEquals(UiText.DynamicString("9:00/9"), legend.limits.single().value)
    }

    @Test fun invalidZoneFallsBackToMoscowForStartAndSafetyDeadline() {
        val race = Race(timeZone = "Unknown/Zone", startAt = now, legend = Legend(safetyDeadline = now))
        val state = detail(race)
        val expected = detail(race.copy(timeZone = RACE_TIME_ZONE)).header.start
        assertTrue(expected.orEmpty().startsWith("03:00, "))
        assertEquals(expected, state.header.start)
        assertEquals(UiText.DynamicString(expected.orEmpty()), state.legend.limits.single().value)
    }

    @Test fun unsupportedContactPreservesOriginalTextWithoutLink() {
        val text = "Спросить у арбитра 1234567"
        val arbiter = detail(Race(arbiters = listOf("a"), arbiterInfo = mapOf("a" to ArbiterInfo("Аня", text)))).legend.arbiters.single()
        assertEquals(text, arbiter.contact)
        assertEquals(null, arbiter.uri)
    }
}
