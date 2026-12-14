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
    /** A unique constraint was violated (e.g., duplicate crew number). */
    data object AlreadyExists : AppError() {
        override val displayMessage = "Already exists"
    }
    data class NetworkError(val message: String) : AppError() {
        override val displayMessage get() = message
    }
    data class ParseError(val field: String) : AppError() {
        override val displayMessage get() = "Invalid $field"
    }
}
