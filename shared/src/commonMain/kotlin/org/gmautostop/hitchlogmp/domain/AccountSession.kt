package org.gmautostop.hitchlogmp.domain

import kotlinx.coroutines.flow.StateFlow

/** A sign-in method to attach to an anonymous account or to sign in with. */
sealed interface AccountCredential {
    data class EmailPassword(val email: String, val password: String) : AccountCredential {
        override fun toString() = "EmailPassword(email=$email)"
    }

    /** Tokens from Google Sign-In (KMPAuth on Android/iOS). */
    data class Google(val idToken: String, val accessToken: String?) : AccountCredential {
        override fun toString() = "Google"
    }
}

enum class LinkResult {
    /** The anonymous account now has the sign-in method; uid and chronicles are kept. */
    LINKED,

    /** The Google account or email already belongs to another account: nothing changed. */
    ALREADY_IN_USE,

    /** An operation completed but with a recoverable error (e.g., email verification send failed). */
    ERROR,

    /** The browser popup was closed without changing the session. */
    CANCELLED,
}

/**
 * Converting an anonymous account into a regular one (docs/RACE_SERVICE_ARCHITECTURE.md §5.1):
 * only regular accounts get an invite code and can be linked to races.
 */
interface AccountSession {
    val currentUser: StateFlow<User?>

    /**
     * Links [credential] to the current anonymous account (`linkWithCredential`): the uid stays,
     * so chronicles stay. Returns [LinkResult.ALREADY_IN_USE] when the credential belongs to
     * another account; other failures are thrown.
     */
    suspend fun linkAnonymousAccount(credential: AccountCredential): LinkResult

    /** Browser Google popup linking, implemented by the Firebase JS target. */
    suspend fun linkAnonymousWithGooglePopup(): LinkResult = LinkResult.ERROR

    /** Browser Google popup sign-in, used only after the user confirms an account conflict. */
    suspend fun signInWithGooglePopup() { error("Google popup sign-in is unavailable") }

    /**
     * Signs in to the existing account of [credential], leaving the anonymous one: its chronicles
     * stay with the anonymous account and are not available any more (moving them is not in MVP).
     */
    suspend fun signInWith(credential: AccountCredential)

    /**
     * Sends an email verification to the current user's email.
     * Returns [LinkResult.LINKED] on success, [LinkResult.ERROR] if sending failed.
     * Other failures are thrown.
     */
    suspend fun sendEmailVerification(): LinkResult
}
