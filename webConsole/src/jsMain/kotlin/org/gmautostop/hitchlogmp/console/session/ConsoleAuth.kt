package org.gmautostop.hitchlogmp.console.session

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.gmautostop.hitchlogmp.data.AuthService
import org.gmautostop.hitchlogmp.data.toUser
import org.gmautostop.hitchlogmp.domain.User

/** What the console needs from authentication. A seam for tests; the app binds [FirebaseConsoleAuth]. */
interface ConsoleAuth {
    /**
     * Current user. The first value arrives only after Firebase has restored the saved session,
     * so until then the console shows a loader instead of the sign-in form.
     */
    val users: Flow<User?>

    suspend fun signIn(email: String, password: String)

    suspend fun signOut()
}

class FirebaseConsoleAuth(private val authService: AuthService) : ConsoleAuth {
    // Not AuthService.currentUser: that StateFlow starts with null before the session is restored.
    override val users: Flow<User?> = authService.auth.authStateChanged.map { it?.toUser() }

    override suspend fun signIn(email: String, password: String) =
        authService.signInWithEmailAndPassword(email, password)

    override suspend fun signOut() = authService.signOut()
}
