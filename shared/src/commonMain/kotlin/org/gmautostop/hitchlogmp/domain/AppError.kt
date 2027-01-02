package org.gmautostop.hitchlogmp.domain

sealed class AppError {
    abstract val displayMessage: String

    data object NotAuthenticated : AppError() {
        override val displayMessage = "Not authenticated"
    }
    data object NotFound : AppError() {
        override val displayMessage = "Not found"
    }
    /** The operation needs an account with a sign-in method (anonymous accounts get no invite code). */
    data object AccountRequired : AppError() {
        override val displayMessage = "Account required"
    }
    data object ProfileNameRequired : AppError() {
        override val displayMessage = "Profile name required"
    }
    /** A unique constraint was violated (e.g., duplicate crew number). */
    data object AlreadyExists : AppError() {
        override val displayMessage = "Already exists"
    }
    data class RaceRoleConflict(val existingRole: Role) : AppError() {
        enum class Role { ARBITER, PARTICIPANT }
        override val displayMessage = "Account already has the race role $existingRole"
    }
    data object RaceChroniclePublished : AppError() {
        override val displayMessage = "Race chronicle is read-only after publication"
    }
    data object RaceChronicleFinished : AppError() {
        override val displayMessage = "Race chronicle locked after finish"
    }
    data object RaceFinishModeUnavailable : AppError() {
        override val displayMessage = "Race finish mode unavailable"
    }
    data class NetworkError(val message: String) : AppError() {
        override val displayMessage get() = message
    }
    data class ParseError(val field: String) : AppError() {
        override val displayMessage get() = "Invalid $field"
    }
}
