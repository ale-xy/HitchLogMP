package org.gmautostop.hitchlogmp.console.session

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.gmautostop.hitchlogmp.domain.User
import kotlin.test.Test
import kotlin.test.assertEquals

class SessionStoreTest {

    @Test
    fun userMapsToSessionState() {
        assertEquals(SessionState.SignedOut, null.toSessionState())
        assertEquals(SessionState.SignedOut, User(id = "anon", isAnonymous = true).toSessionState())
        assertEquals(
            SessionState.SignedIn(userId = "u1", email = "judge@example.com"),
            User(id = "u1", isAnonymous = false, email = "judge@example.com").toSessionState(),
        )
    }

    @Test
    fun initializingUntilFirebaseReportsUser() = runTest(UnconfinedTestDispatcher()) {
        val userFlow = MutableSharedFlow<User?>()
        val auth = object : ConsoleAuth {
            override val users = userFlow
            override val repositoryUserIds = emptyFlow<String?>()
            override suspend fun register(email: String, password: String) = Unit
            override suspend fun signIn(email: String, password: String) = Unit
            override suspend fun signInWithGoogle() = Unit
            override suspend fun signOut() = Unit
        }
        val store = SessionStore(auth, backgroundScope)

        assertEquals(SessionState.Initializing, store.state.value)

        userFlow.emit(User(id = "u1", isAnonymous = false, email = "judge@example.com"))
        assertEquals(SessionState.SignedIn("u1", "judge@example.com"), store.state.value)

        userFlow.emit(null)
        assertEquals(SessionState.SignedOut, store.state.value)
    }

    @Test
    fun signOutCallsAuth() = runTest(UnconfinedTestDispatcher()) {
        val auth = FakeConsoleAuth()
        auth.usersFlow.value = User(id = "u1", isAnonymous = false)
        val store = SessionStore(auth, backgroundScope)
        assertEquals(SessionState.SignedIn("u1", null), store.state.value)

        store.signOut()
        assertEquals(1, auth.signOutCalls)
        assertEquals(SessionState.SignedOut, store.state.value)
    }

    @Test
    fun staysInitializingWithoutAnswer() = runTest(UnconfinedTestDispatcher()) {
        val auth = object : ConsoleAuth {
            override val users = emptyFlow<User?>()
            override val repositoryUserIds = emptyFlow<String?>()
            override suspend fun register(email: String, password: String) = Unit
            override suspend fun signIn(email: String, password: String) = Unit
            override suspend fun signInWithGoogle() = Unit
            override suspend fun signOut() = Unit
        }
        val store = SessionStore(auth, backgroundScope)
        assertEquals(SessionState.Initializing, store.state.value)
    }
}
