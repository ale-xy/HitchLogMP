package org.gmautostop.hitchlogmp.console.races

import org.gmautostop.hitchlogmp.domain.AppError

/** A failed read or write of race data, as shown to the user (texts: `Strings.consoleError`). */
sealed interface ConsoleError {
    data object NotAuthenticated : ConsoleError

    /** Rules refused: e.g. the user is no longer a manager of the race. */
    data object PermissionDenied : ConsoleError

    /** The race was deleted (or never existed). */
    data object NotFound : ConsoleError

    data object Unexpected : ConsoleError
    data object AlreadyArbiter : ConsoleError
    data object AlreadyParticipant : ConsoleError

    data class Other(val message: String) : ConsoleError
}

fun AppError.toConsoleError(): ConsoleError = when (this) {
    AppError.NotAuthenticated -> ConsoleError.NotAuthenticated
    AppError.NotFound -> ConsoleError.NotFound
    is AppError.RaceRoleConflict -> when (existingRole) {
        AppError.RaceRoleConflict.Role.ARBITER -> ConsoleError.AlreadyArbiter
        AppError.RaceRoleConflict.Role.PARTICIPANT -> ConsoleError.AlreadyParticipant
    }
    // Firestore: "Missing or insufficient permissions." (code permission-denied)
    is AppError.NetworkError ->
        if (message.contains("permission", ignoreCase = true)) ConsoleError.PermissionDenied
        else ConsoleError.Other(message)
    else -> ConsoleError.Other(displayMessage)
}
