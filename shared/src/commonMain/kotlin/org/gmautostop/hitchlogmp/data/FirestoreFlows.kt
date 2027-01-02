package org.gmautostop.hitchlogmp.data

import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import dev.gitlive.firebase.firestore.code
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.User
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.lighthousegames.logging.logging

internal class NotAuthenticatedException : Exception("Not authenticated")
internal class NotFoundException(id: String) : Exception("Document $id doesn't exist")
internal class RaceRoleConflictException(val role: AppError.RaceRoleConflict.Role) : Exception()
internal class ProfileNameRequiredException : Exception("Profile name required")
internal class AccountRequiredException : Exception("An account with a sign-in method is required")

/**
 * A snapshot listener denied by the security rules. For a log's records/history this is usually
 * transient: rules check the log document, and right after the log is created (or when
 * queued offline writes are sent on reconnect) the listen can reach the server before the log.
 * Same check on every platform: GitLive maps Android/iOS/JS errors to [FirebaseFirestoreException].
 */
internal fun Throwable.isPermissionDenied(): Boolean =
    this is FirebaseFirestoreException && code == FirestoreExceptionCode.PERMISSION_DENIED

internal fun Throwable.toAppError(fallbackMessage: String = "Unknown error"): AppError = when (this) {
    is NotAuthenticatedException -> AppError.NotAuthenticated
    is NotFoundException -> AppError.NotFound
    is ProfileNameRequiredException -> AppError.ProfileNameRequired
    is AccountRequiredException -> AppError.AccountRequired
    is RaceRoleConflictException -> AppError.RaceRoleConflict(role)
    else -> AppError.NetworkError(message ?: fallbackMessage)
}

/**
 * Flow helpers shared by the Firestore repositories: one-shot operations as [Response] flows and
 * snapshot listeners bound to the signed-in user (re-subscribed on PERMISSION_DENIED with a backoff).
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class FirestoreFlows(
    private val authService: AuthService,
    private val syncTracker: FirestoreSyncTracker,
) {
    fun <T> repositoryFlow(isWrite: Boolean = false, body: suspend () -> T): Flow<Response<T>> =
        flow {
            emit(Response.Loading())
            val result = body()
            if (isWrite) {
                trackPendingWrite()
            }
            emit(Response.Success(result))
        }.catch { error ->
            val appError = error.toAppError()
            log.e(err = error) { appError.displayMessage }
            emit(Response.Failure(appError))
        }.flowOn(Dispatchers.Default)

    /**
     * Wraps a Firestore snapshot query with authentication check.
     * Automatically cancels the listener when user logs out.
     * Re-subscribes on PERMISSION_DENIED with a bounded backoff ([retryWithBackoff], [BackoffPolicy]).
     *
     * @param onUnauthenticated Flow to emit when user is not authenticated
     * @param errorMessage Error message prefix for logging
     * @param snapshotQuery Lambda that creates the Firestore snapshot flow when authenticated
     */
    fun <T> authenticatedSnapshot(
        errorMessage: String,
        onUnauthenticated: () -> Flow<T>,
        retryAfterSnapshot: Boolean = true,
        snapshotQuery: (userId: String) -> Flow<T>
    ): Flow<Response<T>> {
        return authService.currentUser
            .map { user -> user?.id }
            .flatMapLatest { userId ->
                if (userId == null) {
                    onUnauthenticated()
                } else {
                    // A listener terminated by PERMISSION_DENIED is not re-attached by Firestore:
                    // subscribe again with a backoff; after the retries the error goes on as before.
                    var hasSnapshot = false
                    snapshotQuery(userId).onEach { hasSnapshot = true }.retryWithBackoff(
                        onRetry = { cause, retry, delay ->
                            log.w { "$errorMessage: ${cause.message}; re-subscribing in $delay (retry $retry)" }
                        },
                        shouldRetry = { it.isPermissionDenied() && (retryAfterSnapshot || !hasSnapshot) },
                    )
                }
            }
            .map<T, Response<T>> { Response.Success(it) }
            .catch { error ->
                log.e(err = error) { "$errorMessage: ${error.message}" }
                emit(Response.Failure(error.toAppError(errorMessage)))
            }
            .flowOn(Dispatchers.Default)
    }

    /** Snapshot bound to the user; emits [emptyValue] when the user logs out. */
    fun <T> authenticatedSnapshot(
        emptyValue: T,
        errorMessage: String,
        snapshotQuery: (userId: String) -> Flow<T>
    ): Flow<Response<T>> = authenticatedSnapshot(
        errorMessage = errorMessage,
        onUnauthenticated = { flow { emit(emptyValue) } },
        snapshotQuery = snapshotQuery
    )

    /** Snapshot bound to the user; fails with [AppError.NotAuthenticated] when the user logs out. */
    fun <T> authenticatedSnapshot(
        errorMessage: String,
        retryAfterSnapshot: Boolean = true,
        snapshotQuery: (userId: String) -> Flow<T>
    ): Flow<Response<T>> = authenticatedSnapshot(
        errorMessage = errorMessage,
        onUnauthenticated = { flow { throw NotAuthenticatedException() } },
        retryAfterSnapshot = retryAfterSnapshot,
        snapshotQuery = snapshotQuery
    )

    fun trackPendingWrite() = syncTracker.trackWrite()

    /** The signed-in user's id, or [NotAuthenticatedException]. */
    fun requireAuth(): String = requireUser().id

    fun requireUser(): User = authService.currentUser.value ?: throw NotAuthenticatedException()

    /** The signed-in user with a sign-in method (not anonymous), or [AccountRequiredException]. */
    fun requireAccount(): User = requireUser().also { if (it.isAnonymous) throw AccountRequiredException() }

    companion object {
        private val log = logging("FirestoreFlows")
    }
}
