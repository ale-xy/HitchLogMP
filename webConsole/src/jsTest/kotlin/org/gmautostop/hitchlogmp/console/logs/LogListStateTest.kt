package org.gmautostop.hitchlogmp.console.logs

import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.datetime.TimeZone
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.test.Test
import kotlin.test.assertEquals

class LogListStateTest {
    // 2026-12-09T22:30:00Z: 09.12 in UTC, 10.12 in Moscow (UTC+3)
    private val lateEvening = Timestamp(1_796_855_400, 0)

    private fun log(id: String, name: String = "Хроника $id", team: String? = null, timeZone: String? = null) =
        HitchLog(id = id, userId = "u1", name = name, creationTime = lateEvening, team = team, timeZone = timeZone)

    @Test
    fun loadingAndEmpty() {
        assertEquals(LogListState.Loading, Response.Loading<List<HitchLog>>().toLogListState(TimeZone.UTC))
        assertEquals(LogListState.Empty, Response.Success(emptyList<HitchLog>()).toLogListState(TimeZone.UTC))
    }

    @Test
    fun itemsKeepOrderAndAreFormatted() {
        val state = Response.Success(listOf(log("b", team = "Команда 7"), log("a", team = "  ")))
            .toLogListState(TimeZone.UTC)

        assertEquals(
            LogListState.Loaded(
                listOf(
                    LogListItem(id = "b", name = "Хроника b", date = "09.12.2026", team = "Команда 7"),
                    LogListItem(id = "a", name = "Хроника a", date = "09.12.2026", team = null),
                )
            ),
            state,
        )
    }

    @Test
    fun dateWithoutChronicleZoneUsesDeviceZone() {
        js("require('@js-joda/timezone')") // time zone database, as in main()
        val item = log("a").toLogListItem(TimeZone.of("Europe/Moscow"))
        assertEquals("10.12.2026", item.date)
    }

    @Test
    fun dateUsesChronicleZoneOverDeviceZone() {
        js("require('@js-joda/timezone')") // time zone database, as in main()
        val item = log("a", timeZone = "Europe/Moscow").toLogListItem(TimeZone.UTC)
        assertEquals("10.12.2026", item.date)
    }

    @Test
    fun dateWithUnknownChronicleZoneUsesDeviceZone() {
        val item = log("a", timeZone = "Mars/Olympus").toLogListItem(TimeZone.UTC)
        assertEquals("09.12.2026", item.date)
    }

    @Test
    fun errorsAreClassified() {
        fun stateOf(error: AppError) = Response.Failure<List<HitchLog>>(error).toLogListState(TimeZone.UTC)

        assertEquals(LogListState.Error(LogListError.NotAuthenticated), stateOf(AppError.NotAuthenticated))
        assertEquals(
            LogListState.Error(LogListError.PermissionDenied),
            stateOf(AppError.NetworkError("Missing or insufficient permissions.")),
        )
        assertEquals(LogListState.Error(LogListError.Other("offline")), stateOf(AppError.NetworkError("offline")))
    }
}
