package org.gmautostop.hitchlogmp.ui.races

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.Legend
import org.gmautostop.hitchlogmp.domain.model.race.MyRace
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.ui.ViewState

class RacesMappingTest {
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
        val race = Race(id = "r", startAt = now)
        val state = assertIs<ViewState.Show<MyRacesState>>(mapMyRaces(Response.Success(listOf(MyRace(race, 7))), now)).value
        assertEquals(listOf(MyRace(race, 7)), state.upcoming)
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
}
