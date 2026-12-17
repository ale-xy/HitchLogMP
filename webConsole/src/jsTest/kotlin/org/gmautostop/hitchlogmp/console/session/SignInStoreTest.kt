package org.gmautostop.hitchlogmp.console.session

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.gmautostop.hitchlogmp.domain.User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FakeConsoleAuth : ConsoleAuth {
    val usersFlow = MutableStateFlow<User?>(null)
    override val users: Flow<User?> = usersFlow
    val repositoryUserIdsFlow = MutableStateFlow<String?>(null)
    override val repositoryUserIds: Flow<String?> = repositoryUserIdsFlow

    val signInCalls = mutableListOf<Pair<String, String>>()
    var signInResult: CompletableDeferred<Unit> = CompletableDeferred(Unit)
    var signOutCalls = 0

    override suspend fun signIn(email: String, password: String) {
        signInCalls += email to password
        signInResult.await()
    }

    val registrations = mutableListOf<String>()

    override suspend fun register(email: String, password: String) {
        registrations += email
        signInResult.await()
    }

    var googleCalls = 0
    var googleResult: CompletableDeferred<Unit> = CompletableDeferred(Unit)

    override suspend fun signInWithGoogle() {
        googleCalls++
        googleResult.await()
    }

    override suspend fun signOut() {
        signOutCalls++
        usersFlow.value = null
    }
}

class SignInStoreTest {
    private val auth = FakeConsoleAuth()

    private fun TestScope.store() = SignInStore(auth, backgroundScope)

    @Test
    fun registrationValidatesAndWaitsForSession() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        val session = SessionStore(auth, backgroundScope)
        store.toggleRegistration()
        store.onEmailChange("bad")
        store.submit()
        assertEquals(SignInError.InvalidEmail, store.state.value.error)
        store.onEmailChange(" new@example.org ")
        store.onPasswordChange("short")
        store.submit()
        assertEquals(SignInError.WeakPassword, store.state.value.error)
        store.onPasswordChange("secret")
        store.submit()
        assertEquals(SignInError.PasswordMismatch, store.state.value.error)
        store.onConfirmationChange("secret")
        auth.signInResult = CompletableDeferred()
        store.submit()
        store.toggleRegistration()
        store.submit()
        store.signInWithGoogle()
        assertEquals(listOf("new@example.org"), auth.registrations)
        assertEquals(0, auth.googleCalls)
        assertTrue(store.state.value.registering)
        auth.signInResult.complete(Unit)
        assertEquals(SignInFormState(email = "new@example.org"), store.state.value)
        assertEquals(SessionState.SignedOut, session.state.value)
    }

    @Test
    fun registrationFailureAllowsLoginWithoutRetainingPasswords() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.toggleRegistration()
        store.onEmailChange("used@example.org")
        store.onPasswordChange("secret")
        store.onConfirmationChange("secret")
        auth.signInResult = CompletableDeferred()
        store.submit()
        auth.signInResult.completeExceptionally(Exception("auth/email-already-in-use"))
        assertEquals(SignInError.EmailTaken, store.state.value.error)
        assertEquals("", store.state.value.password)
        assertEquals("", store.state.value.confirmation)
        store.toggleRegistration()
        assertEquals(SignInFormState(email = "used@example.org"), store.state.value)
    }

    @Test
    fun emptyEmailIsRejectedWithoutRequest() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.onPasswordChange("secret")
        store.submit()
        assertEquals(SignInError.EmptyEmail, store.state.value.error)
        assertTrue(auth.signInCalls.isEmpty())
    }

    @Test
    fun emptyPasswordIsRejectedWithoutRequest() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.onEmailChange("judge@example.com")
        store.submit()
        assertEquals(SignInError.EmptyPassword, store.state.value.error)
        assertTrue(auth.signInCalls.isEmpty())
    }

    @Test
    fun successTrimsEmailAndClearsPassword() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        auth.signInResult = CompletableDeferred()
        store.onEmailChange("  judge@example.com ")
        store.onPasswordChange("secret")
        store.submit()

        assertTrue(store.state.value.inProgress)
        assertEquals(listOf("judge@example.com" to "secret"), auth.signInCalls)

        auth.signInResult.complete(Unit)
        val state = store.state.value
        assertFalse(state.inProgress)
        assertNull(state.error)
        assertEquals("judge@example.com", state.email)
        assertEquals("", state.password)
    }

    @Test
    fun secondSubmitWhileInProgressIsIgnored() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        auth.signInResult = CompletableDeferred()
        store.onEmailChange("judge@example.com")
        store.onPasswordChange("secret")
        store.submit()
        store.submit()
        assertEquals(1, auth.signInCalls.size)
    }

    @Test
    fun firebaseErrorIsMappedAndPasswordKept() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        auth.signInResult = CompletableDeferred<Unit>().apply {
            completeExceptionally(Exception("auth/invalid-credential: Firebase: Error (auth/invalid-credential)."))
        }
        store.onEmailChange("judge@example.com")
        store.onPasswordChange("wrong")
        store.submit()

        val state = store.state.value
        assertFalse(state.inProgress)
        assertEquals(SignInError.InvalidCredentials, state.error)
        assertEquals("wrong", state.password)
    }

    @Test
    fun googleSignInKeepsEmailAndIgnoresSecondClick() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        auth.googleResult = CompletableDeferred()
        store.onEmailChange("judge@example.com")
        store.signInWithGoogle()
        store.signInWithGoogle()
        store.submit()

        assertTrue(store.state.value.inProgress)
        assertEquals(1, auth.googleCalls)
        assertTrue(auth.signInCalls.isEmpty())

        auth.googleResult.complete(Unit)
        assertFalse(store.state.value.inProgress)
        assertNull(store.state.value.error)
        assertEquals("judge@example.com", store.state.value.email)
    }

    @Test
    fun closedGooglePopupShowsNoError() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        auth.googleResult = CompletableDeferred<Unit>().apply {
            completeExceptionally(Exception("Firebase: Error (auth/popup-closed-by-user)."))
        }
        store.signInWithGoogle()
        assertFalse(store.state.value.inProgress)
        assertNull(store.state.value.error)
    }

    @Test
    fun blockedGooglePopupIsReported() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        auth.googleResult = CompletableDeferred<Unit>().apply {
            completeExceptionally(Exception("Firebase: Error (auth/popup-blocked)."))
        }
        store.signInWithGoogle()
        assertEquals(SignInError.PopupBlocked, store.state.value.error)
    }

    @Test
    fun editingClearsError() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.submit()
        assertEquals(SignInError.EmptyEmail, store.state.value.error)
        store.onEmailChange("j")
        assertNull(store.state.value.error)
    }

    @Test
    fun errorCodesAreMapped() {
        assertEquals(SignInError.InvalidCredentials, signInErrorFromCode("auth/wrong-password"))
        assertEquals(SignInError.InvalidCredentials, signInErrorFromCode("auth/user-not-found"))
        assertEquals(SignInError.InvalidEmail, signInErrorFromCode("auth/invalid-email"))
        assertEquals(SignInError.UserDisabled, signInErrorFromCode("auth/user-disabled"))
        assertEquals(SignInError.TooManyRequests, signInErrorFromCode("auth/too-many-requests"))
        assertEquals(SignInError.Network, signInErrorFromCode("auth/network-request-failed"))
        assertEquals(SignInError.OperationNotAllowed, signInErrorFromCode("auth/operation-not-allowed"))
        assertEquals(SignInError.SiteNotAllowed, signInErrorFromCode("auth/permission-denied-on-the-service"))
        assertEquals(SignInError.SiteNotAllowed, signInErrorFromCode("auth/requests-from-referer-http://localhost:8080-are-blocked"))
        assertEquals(SignInError.SiteNotAllowed, signInErrorFromCode("auth/unauthorized-domain"))
        assertEquals(SignInError.Cancelled, signInErrorFromCode("auth/popup-closed-by-user"))
        assertEquals(SignInError.Cancelled, signInErrorFromCode("auth/cancelled-popup-request"))
        assertEquals(
            SignInError.AccountExistsWithOtherMethod,
            signInErrorFromCode("auth/account-exists-with-different-credential"),
        )
        assertEquals(SignInError.Unknown, signInErrorFromCode("auth/api-key-not-valid"))
        assertEquals(SignInError.Unknown, signInErrorFromCode(null))
    }

    @Test
    fun codeIsFoundInExceptionMessage() {
        assertEquals(
            SignInError.TooManyRequests,
            signInErrorOf(Exception("auth/too-many-requests: Firebase: Error (auth/too-many-requests)."))
        )
        assertEquals(SignInError.Unknown, signInErrorOf(Exception("boom")))
        assertEquals(SignInError.Unknown, signInErrorOf(Exception()))
    }
}
