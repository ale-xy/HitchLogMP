package org.gmautostop.hitchlogmp.console.logs

import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.gmautostop.hitchlogmp.dateFormat
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.logic.timeZoneOrDevice
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.time.Instant

/** One row of the chronicle list. Ready for display: no formatting in components. */
data class LogListItem(
    val id: String,
    val name: String,
    /** Creation date in the chronicle's time zone, `dd.MM.yyyy`. */
    val date: String,
    val team: String?,
)

sealed interface LogListError {
    data object NotAuthenticated : LogListError
    data object PermissionDenied : LogListError
    data class Other(val message: String) : LogListError
}

sealed interface LogListState {
    data object Loading : LogListState
    data object Empty : LogListState
    data class Loaded(val items: List<LogListItem>) : LogListState
    data class Error(val error: LogListError) : LogListState
}

/** @param deviceTimeZone Used for chronicles without a (valid) `timeZone` field. */
fun Response<List<HitchLog>>.toLogListState(deviceTimeZone: TimeZone): LogListState = when (this) {
    is Response.Loading -> LogListState.Loading
    is Response.Failure -> LogListState.Error(error.toLogListError())
    is Response.Success ->
        if (data.isEmpty()) LogListState.Empty
        else LogListState.Loaded(data.map { it.toLogListItem(deviceTimeZone) })
}

fun HitchLog.toLogListItem(deviceTimeZone: TimeZone) = LogListItem(
    id = id,
    name = name,
    date = creationTime.formatDate(timeZoneOrDevice(timeZone, deviceTimeZone)),
    team = team?.takeIf { it.isNotBlank() },
)

private fun Timestamp.formatDate(timeZone: TimeZone): String =
    dateFormat.format(Instant.fromEpochSeconds(seconds).toLocalDateTime(timeZone).date)

private fun AppError.toLogListError(): LogListError = when (this) {
    AppError.NotAuthenticated -> LogListError.NotAuthenticated
    // Firestore: "Missing or insufficient permissions." (code permission-denied)
    is AppError.NetworkError ->
        if (message.contains("permission", ignoreCase = true)) LogListError.PermissionDenied
        else LogListError.Other(message)
    else -> LogListError.Other(displayMessage)
}
