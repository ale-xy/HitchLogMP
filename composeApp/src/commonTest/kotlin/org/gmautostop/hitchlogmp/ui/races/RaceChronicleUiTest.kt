package org.gmautostop.hitchlogmp.ui.races

import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.race.MyRace
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.ui.ViewState
import org.gmautostop.hitchlogmp.ui.editlog.EditLogState
import org.gmautostop.hitchlogmp.ui.loglist.mapChronicles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RaceChronicleUiTest {
    @Test
    fun raceLinkCandidatesContainOnlyOwnedPersonalLogs() {
        val personal = HitchLog(id = "personal", userId = "me")
        val raceLog = HitchLog(id = "race", userId = "me", raceId = "r1")
        val malformed = HitchLog(id = "missing-owner")

        assertEquals(listOf(personal), eligibleLogsForRaceLink(listOf(personal, raceLog, malformed)))
    }

    @Test
    fun raceChronicleLinkSheetNeedsCrewAndResolvedCrewLogState() {
        val participant = Participant(id = "p1")
        val log = HitchLog(id = "l1", userId = "me", raceId = "r1", participantId = "p1")

        assertFalse(canOfferRaceChronicleLink(null, true, null))
        assertFalse(canOfferRaceChronicleLink(participant, false, null))
        assertFalse(canOfferRaceChronicleLink(participant, true, log))
        assertTrue(canOfferRaceChronicleLink(participant, true, null))
    }

    @Test
    fun raceChronicleTimeZoneIsLockedInEditState() {
        assertTrue(EditLogState(log = HitchLog(id = "l1", raceId = "r1")).isRaceChronicle)
        assertFalse(EditLogState(log = HitchLog(id = "l2")).isRaceChronicle)
    }

    @Test
    fun listCombinesPartnerRaceLogsAndAddsRaceTitleChip() {
        val personal = HitchLog(id = "personal", userId = "me")
        val raceLog = HitchLog(id = "race", userId = "partner", raceId = "r1")
        val race = Race(id = "r1", name = "Гонка №187")

        val state = mapChronicles(
            personal = Response.Success(listOf(personal)),
            raceLogs = Response.Success(listOf(raceLog)),
            races = Response.Success(listOf(MyRace(race, participantNumber = 12))),
        )

        val logs = assertIs<ViewState.Show<List<org.gmautostop.hitchlogmp.ui.loglist.HitchLogUi>>>(state).value
        assertEquals(listOf("personal", "race"), logs.map { it.id })
        assertEquals(null, logs.first().raceTitle)
        assertEquals(race.displayTitle(), logs.last().raceTitle)
    }
}
