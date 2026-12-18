package org.gmautostop.hitchlogmp.data

import dev.gitlive.firebase.auth.AuthCredential
import dev.gitlive.firebase.auth.EmailAuthProvider
import dev.gitlive.firebase.auth.FirebaseAuth
import dev.gitlive.firebase.auth.FirebaseAuthUserCollisionException
import dev.gitlive.firebase.auth.FirebaseUser
import dev.gitlive.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import org.gmautostop.hitchlogmp.domain.AccountCredential
import org.gmautostop.hitchlogmp.domain.AccountSession
import org.gmautostop.hitchlogmp.domain.LinkResult
import org.gmautostop.hitchlogmp.domain.User
import org.lighthousegames.logging.logging

class AuthService(
    val auth: FirebaseAuth,
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) : AccountSession {

    private val log = logging("AuthService")

    val currentUserId: String
        get() = auth.currentUser?.uid.toString()

    val isAuthenticated: Boolean
        get() = auth.currentUser != null

    /**
     * Linking a sign-in method keeps the uid, so `authStateChanged` does not fire on every platform:
     * the linked user is pushed here.
     */
    private val linkedUsers = MutableSharedFlow<User?>(extraBufferCapacity = 1)

    override val currentUser: StateFlow<User?> =
        merge(
            auth.authStateChanged.map {
                log.d { "Auth state changed: uid=${it?.uid}, isAnonymous=${it?.isAnonymous}" }
                it?.toUser()
            },
            linkedUsers,
        ).stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = auth.currentUser?.toUser()
        )

    private suspend fun launchWithAwait(block : suspend  () -> Unit) {
        scope.async {
            block()
        }.await()
    }

    suspend fun signInAnonymously() {
        launchWithAwait {
            auth.signInAnonymously()
        }
    }

    suspend fun refreshAuthState() {
        launchWithAwait {
            auth.currentUser?.reload()
            log.d { "Auth state refreshed: uid=${auth.currentUser?.uid}" }
        }
    }

    suspend fun signOut() {
        val user = auth.currentUser
        val cleanupFailure = endSession(
            deleteAnonymous = if (user?.isAnonymous == true) user::delete else null,
            signOut = { auth.signOut() },
        )
        if (cleanupFailure != null) {
            log.w(err = cleanupFailure) { "Signed out locally, anonymous account deletion failed" }
        }
    }

    suspend fun signInWithEmailAndPassword(email: String, password: String) {
        launchWithAwait {
            auth.signInWithEmailAndPassword(email, password)
        }
    }

    /** A successful registration signs in the new account even if sending verification fails. */
    suspend fun createUserWithEmailAndPassword(email: String, password: String): Boolean =
        scope.async {
            // Keep both steps in the service scope when the sign-in screen closes on auth change.
            val created = auth.createUserWithEmailAndPassword(email, password).user
            created != null && sendVerificationTo(created)
        }.await()

    suspend fun sendPasswordResetEmail(email: String) {
        launchWithAwait {
            auth.sendPasswordResetEmail(email)
        }
    }

    override suspend fun sendEmailVerification(): LinkResult =
        scope.async {
            val user = auth.currentUser ?: throw IllegalStateException("Not signed in")
            if (sendVerificationTo(user)) LinkResult.LINKED else LinkResult.ERROR
        }.await()

    private suspend fun sendVerificationTo(user: FirebaseUser): Boolean = try {
        user.sendEmailVerification()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.w(err = e) { "Email verification failed" }
        false
    }

    override suspend fun linkAnonymousAccount(credential: AccountCredential): LinkResult =
        scope.async {
            val user = auth.currentUser ?: throw IllegalStateException("Not signed in")
            check(user.isAnonymous) { "Only an anonymous account is converted" }
            val linked = try {
                user.linkWithCredential(credential.toAuthCredential()).user ?: auth.currentUser
            } catch (e: FirebaseAuthUserCollisionException) {
                log.i { "Link: credential already in use (${credential})" }
                return@async LinkResult.ALREADY_IN_USE
            }
            val tokenRefreshed = publishLinkedUser(linked)
            if (credential is AccountCredential.EmailPassword) {
                // Email verification is best-effort; failure doesn't affect link success.
                try {
                    linked?.sendEmailVerification()
                } catch (e: Exception) {
                    log.w(err = e) { "Email verification after link failed" }
                }
            }
            log.d { "Anonymous account linked: uid=${linked?.uid}, providers=${linked?.toUser()?.providerIds}, tokenRefreshed=$tokenRefreshed" }
            LinkResult.LINKED
        }.await()

    internal suspend fun publishLinkedUser(linked: FirebaseUser?): Boolean {
        // Rules check the token's sign_in_provider: refresh it so writes see the regular account.
        // Token refresh failure doesn't mean the link failed — the account is already linked.
        val tokenRefreshed = try {
            linked?.getIdToken(true)
            true
        } catch (e: Exception) {
            log.w(err = e) { "Token refresh after link failed; account is linked but token stale" }
            false
        }
        linkedUsers.emit(linked?.toUser())
        return tokenRefreshed
    }

    override suspend fun signInWith(credential: AccountCredential) {
        launchWithAwait {
            auth.signInWithCredential(credential.toAuthCredential())
        }
    }
}

private fun AccountCredential.toAuthCredential(): AuthCredential = when (this) {
    is AccountCredential.EmailPassword -> EmailAuthProvider.credential(email, password)
    is AccountCredential.Google -> GoogleAuthProvider.credential(idToken, accessToken)
}

fun FirebaseUser.toUser() = User(
    id = uid,
    isAnonymous = isAnonymous,
    email = email ?: providerData.firstNotNullOfOrNull { it.email },
    displayName = displayName?.takeIf { it.isNotBlank() }
        ?: providerData.firstNotNullOfOrNull { info -> info.displayName?.takeIf { it.isNotBlank() } },
    providerIds = providerData.map { it.providerId },
)

/** Remote cleanup needs connectivity. A confirmed local sign-out must also work offline. */
internal suspend fun endSession(
    deleteAnonymous: (suspend () -> Unit)?,
    signOut: suspend () -> Unit,
): Exception? {
    val cleanupFailure = try {
        deleteAnonymous?.invoke()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e
    }
    signOut()
    return cleanupFailure
}
