package org.gmautostop.hitchlogmp.console.chronicles

import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.Instant
import org.gmautostop.hitchlogmp.console.races.FakeRaceRepository
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordHistoryEntry
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.RecordSync
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.toTimestamp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChronicleStoreTest {
    init { js("require('@js-joda/timezone')") }

    private val race = Race(id = "r", createdBy = "owner", arbiters = listOf("judge"), publicPage = true)
    private val races = object : RaceRepository by FakeRaceRepository() {
        val logs = MutableStateFlow<Response<List<HitchLog>>>(Response.Success(emptyList()))
        val crews = MutableStateFlow<Response<List<Participant>>>(Response.Success(listOf(Participant("crew", 7))))
        var logRequests = 0
        override fun observeRace(raceId: String) = flowOf(Response.Success(race))
        override fun observeParticipants(raceId: String) = crews
        override fun observeRaceLogs(raceId: String) = logs.also { logRequests++ }
    }
    private val records = ReadOnlyRecords()

    @Test
    fun organizerWithoutArbiterRoleNeverSubscribesToLogs() = runTest(UnconfinedTestDispatcher()) {
        val list = ChronicleListStore("r", "owner", races, records, backgroundScope) {}
        val detail = ChronicleStore("r", "crew", "owner", races, records, backgroundScope)
        assertIs<ChronicleListState.NoAccess>(list.state.first { it !is ChronicleListState.Loading })
        assertIs<ChronicleContent.NoAccess>(detail.state.first { it.content !is ChronicleContent.Loading }.content)
        assertEquals(0, races.logRequests)
    }

    @Test
    fun missingLogStillShowsCrewAndDetail() = runTest(UnconfinedTestDispatcher()) {
        val list = ChronicleListStore("r", "judge", races, records, backgroundScope) {}
        val detail = ChronicleStore("r", "crew", "judge", races, records, backgroundScope)
        val loaded = assertIs<ChronicleListState.Loaded>(list.state.first { it !is ChronicleListState.Loading })
        assertFalse(loaded.items.single().hasChronicle)
        assertEquals("нет", loaded.items.single().chronicleType)
        assertTrue(loaded.publicPage)
        val missing = assertIs<ChronicleContent.NoLog>(detail.state.first { it.content !is ChronicleContent.Loading }.content)
        assertEquals(7, missing.raceNumber)
        assertTrue(missing.publicPage)
        assertNull(missing.previousCrewId)
        assertNull(missing.nextCrewId)
        assertTrue(records.readIds.isEmpty())
    }

    @Test
    fun crewNavigationWrapsInListOrderWithOrWithoutLog() = runTest(UnconfinedTestDispatcher()) {
        races.crews.value = Response.Success(listOf(Participant("last", 30), Participant("crew", 7), Participant("middle", 12)))
        races.logs.value = Response.Success(listOf(HitchLog(id = "first-log", raceId = "r", participantId = "crew", timeZone = "Europe/Moscow")))

        val first = ChronicleStore("r", "crew", "judge", races, records, backgroundScope)
        val loaded = assertIs<ChronicleContent.Loaded>(first.state.first { it.content !is ChronicleContent.Loading }.content)
        assertEquals("last", loaded.previousCrewId)
        assertEquals("middle", loaded.nextCrewId)

        val last = ChronicleStore("r", "last", "judge", races, records, backgroundScope)
        val noLog = assertIs<ChronicleContent.NoLog>(last.state.first { it.content !is ChronicleContent.Loading }.content)
        assertEquals("middle", noLog.previousCrewId)
        assertEquals("crew", noLog.nextCrewId)
    }

    @Test
    fun bothScreensChooseSameLogAndExposeHistoryFailure() = runTest(UnconfinedTestDispatcher()) {
        val log = HitchLog(id = "b", raceId = "r", participantId = "crew", timeZone = "Europe/Moscow")
        races.logs.value = Response.Success(listOf(log, log.copy(id = "a")))
        val list = ChronicleListStore("r", "judge", races, records, backgroundScope) {}
        val detail = ChronicleStore("r", "crew", "judge", races, records, backgroundScope)
        val loaded = assertIs<ChronicleListState.Loaded>(list.state.first { it !is ChronicleListState.Loading })
        assertEquals("1", loaded.items.single().recordCount)
        val view = assertIs<ChronicleContent.Loaded>(detail.state.first { it.content !is ChronicleContent.Loading }.content).view
        assertEquals("финиш 15:48", view.state)
        assertEquals(setOf("a"), records.readIds)
        records.history.value = Response.Failure(AppError.NotAuthenticated)
        assertEquals("—", (list.state.first { it is ChronicleListState.Loaded && it.items.single().editCount == "—" }
            as ChronicleListState.Loaded).items.single().editCount)
        assertIs<ChronicleContent.Error>(detail.state.first { it.content is ChronicleContent.Error }.content)
    }

    @Test
    fun listAndDetailUseOnlyTheAcceptedTimeInTheChronicleZone() = runTest(UnconfinedTestDispatcher()) {
        val oldLog = HitchLog(id = "log", raceId = "r", participantId = "crew", timeZone = "Asia/Yekaterinburg")
        val list = ChronicleListStore("r", "judge", races, records, backgroundScope) {}
        val detail = ChronicleStore("r", "crew", "judge", races, records, backgroundScope)

        val acceptedAt = Instant.parse("2026-04-18T22:51:00Z").toTimestamp()
        val accepted = RecordSync(acceptedAt, "f", "version")
        for ((marker, expected) in listOf(
            null to "—",
            accepted.copy(acceptedAt = Timestamp.ServerTimestamp) to "—",
            accepted to "19.04.2026 03:51",
        )) {
            races.logs.value = Response.Success(listOf(oldLog.copy(lastRecordSync = marker)))
            val row = assertIs<ChronicleListState.Loaded>(list.state.first { it is ChronicleListState.Loaded }).items.single()
            val view = assertIs<ChronicleContent.Loaded>(detail.state.first { it.content is ChronicleContent.Loaded }.content).view
            assertEquals(expected, row.lastSync)
            assertEquals(expected, view.lastSync)
        }
    }

    @Test
    fun delayedCreateShowsMinutesAfterEventTime() = runTest(UnconfinedTestDispatcher()) {
        val log = HitchLog(id = "b", raceId = "r", participantId = "crew", timeZone = "Europe/Moscow")
        races.logs.value = Response.Success(listOf(log))
        records.history.value = Response.Success(listOf("late" to HitchLogRecordHistoryEntry(
            historyId = "create-late",
            editedAt = Instant.parse("2026-04-18T12:57:00Z"),
            changeType = org.gmautostop.hitchlogmp.domain.model.ChangeType.CREATE,
            time = LocalDateTime(2026, 4, 18, 15, 5),
            type = HitchLogRecordType.LIFT,
            text = "посадка",
        )))

        val detail = ChronicleStore("r", "crew", "judge", races, records, backgroundScope)
        val view = assertIs<ChronicleContent.Loaded>(detail.state.first { it.content !is ChronicleContent.Loading }.content).view

        assertEquals(52L, view.edits.single().lateByMinutes)
    }
}

private class ReadOnlyRecords : Repository {
    val readIds = mutableSetOf<String>()
    val history = MutableStateFlow<Response<List<Pair<String, HitchLogRecordHistoryEntry>>>>(Response.Success(emptyList()))
    override fun getLogHistory(logId: String) = history.also { readIds.add(logId) }
    override fun getLogRecords(logId: String) = flowOf(Response.Success(listOf(
        HitchLogRecord("f", LocalDateTime(2026, 4, 18, 15, 48), HitchLogRecordType.FINISH)
    ))).also { readIds.add(logId) }
    override fun getLogs() = error("Unexpected read")
    override fun getLog(logId: String) = error("Unexpected read")
    override fun getRecord(logId: String, recordId: String) = error("Unexpected read")
    override fun getRecordHistory(logId: String, recordId: String) = error("Unexpected read")
    override fun addLog(log: HitchLog) = error("Unexpected write")
    override fun updateLog(log: HitchLog) = error("Unexpected write")
    override fun deleteLog(id: String) = error("Unexpected write")
    override fun addRecord(logId: String, record: HitchLogRecord) = error("Unexpected write")
    override fun updateRecord(logId: String, record: HitchLogRecord) = error("Unexpected write")
    override fun deleteRecord(logId: String, record: HitchLogRecord) = error("Unexpected write")
    override fun saveRecord(logId: String, record: HitchLogRecord) = error("Unexpected write")
}
