package org.gmautostop.hitchlogmp.console.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.domain.User

sealed interface SessionState {
    /** Firebase has not restored the saved session yet. */
    data object Initializing : SessionState

    data object SignedOut : SessionState

    data class SignedIn(val userId: String, val email: String?, val displayName: String? = null) : SessionState
}

/**
 * Anonymous users (the mobile app signs in anonymously) have no access to the console:
 * it needs a real account, so they are treated as signed out.
 */
fun User?.toSessionState(): SessionState =
    if (this == null || isAnonymous) SessionState.SignedOut
    else SessionState.SignedIn(userId = id, email = email, displayName = displayName)

/** Who is signed in to the console. One per app, lives as long as the page. */
class SessionStore(
    private val auth: ConsoleAuth,
    private val scope: CoroutineScope,
) {
    val state: StateFlow<SessionState> = auth.users
        .map { it.toSessionState() }
        .stateIn(scope, SharingStarted.Eagerly, SessionState.Initializing)

    fun signOut() {
        scope.launch { auth.signOut() }
    }
}
