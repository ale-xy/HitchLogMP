package org.gmautostop.hitchlogmp.console.session

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.gmautostop.hitchlogmp.data.AuthService
import org.gmautostop.hitchlogmp.data.signInWithGooglePopup
import org.gmautostop.hitchlogmp.data.toUser
import org.gmautostop.hitchlogmp.domain.User

/** What the console needs from authentication. A seam for tests; the app binds [FirebaseConsoleAuth]. */
interface ConsoleAuth {
    /**
     * Current user. The first value arrives only after Firebase has restored the saved session,
     * so until then the console shows a loader instead of the sign-in form.
     */
    val users: Flow<User?>

    /**
     * Id of the user the repositories currently see (`AuthService.currentUser`). It can lag behind
     * [users] for a moment after sign-in; per-user queries wait for it.
     */
    val repositoryUserIds: Flow<String?>

    suspend fun register(email: String, password: String)

    suspend fun signIn(email: String, password: String)

    /** Google account in a popup window. The project needs the Google provider enabled. */
    suspend fun signInWithGoogle()

    suspend fun signOut()
}

class FirebaseConsoleAuth(private val authService: AuthService) : ConsoleAuth {
    // Not AuthService.currentUser: that StateFlow starts with null before the session is restored.
    override val users: Flow<User?> = authService.auth.authStateChanged.map { it?.toUser() }

    override val repositoryUserIds: Flow<String?> = authService.currentUser.map { it?.id }

    override suspend fun register(email: String, password: String) {
        authService.createUserWithEmailAndPassword(email, password)
    }

    override suspend fun signIn(email: String, password: String) =
        authService.signInWithEmailAndPassword(email, password)

    // GitLive has no common popup sign-in: call the Firebase JS SDK on the same Auth instance.
    override suspend fun signInWithGoogle() = authService.signInWithGooglePopup()

    override suspend fun signOut() = authService.signOut()
}
