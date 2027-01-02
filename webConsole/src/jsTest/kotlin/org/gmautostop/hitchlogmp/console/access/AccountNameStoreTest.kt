package org.gmautostop.hitchlogmp.console.access

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.gmautostop.hitchlogmp.console.races.FakeProfileRepository
import org.gmautostop.hitchlogmp.console.session.FakeConsoleAuth
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.User
import org.gmautostop.hitchlogmp.domain.model.race.UserProfile
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountNameStoreTest {
    private val auth = FakeConsoleAuth()
    private val profiles = FakeProfileRepository()

    private fun TestScope.names() = AccountNameStore(auth, profiles, backgroundScope)

    @Test
    fun loginRequiresANameEvenForLegacyCodes() = runTest {
        auth.repositoryUserIdsFlow.value = "u1"
        val names = names()
        assertEquals(LoginName.Required(), names.checkLoginName("u1", null))
        profiles.profile = Response.Success(UserProfile("u1", " ", "K7QF2MXA"))
        assertEquals(LoginName.Required(), names.checkLoginName("u1", " "))
        assertEquals(LoginName.Ready, names.checkLoginName("u1", " Иван "))
        assertEquals(listOf("Иван"), profiles.savedNames)
        profiles.profile = Response.Success(UserProfile("u1", "Пётр"))
        assertEquals(LoginName.Ready, names.checkLoginName("u1", "Google"))
        assertEquals(listOf("Иван"), profiles.savedNames)
    }

    @Test
    fun loginCannotProceedOnReadOrWriteError() = runTest {
        auth.repositoryUserIdsFlow.value = "u1"
        val names = names()
        profiles.profile = Response.Failure(AppError.NetworkError("offline"))
        assertEquals(LoginName.Error, names.checkLoginName("u1", "Иван"))
        profiles.profile = Response.Success(null)
        profiles.saveFailure = Response.Failure(AppError.NetworkError("offline"))
        assertEquals(LoginName.Required("Иван"), names.checkLoginName("u1", "Иван"))
    }

    @Test
    fun dialogIsPrefilledAndRejectsBlankName() = runTest(UnconfinedTestDispatcher()) {
        val dialog = NameDialogStore("Иван", names(), backgroundScope)
        assertEquals(NameDialogState("Иван"), dialog.state.value)
        dialog.edit("   ")
        assertTrue(dialog.state.value.blank)
        dialog.submit()
        assertFalse(dialog.state.value.saving)
        assertTrue(profiles.savedNames.isEmpty())
        assertTrue(NameDialogStore(null, names(), backgroundScope).state.value.blank)
    }

    @Test
    fun dialogSavesTrimmedNameAndCloses() = runTest(UnconfinedTestDispatcher()) {
        val dialog = NameDialogStore(null, names(), backgroundScope)
        dialog.edit("  Пётр ")
        profiles.saveGate = CompletableDeferred()
        dialog.submit()
        assertTrue(dialog.state.value.saving)
        dialog.edit("ignored while saving")
        dialog.submit()
        profiles.saveGate!!.complete(Unit)
        assertEquals(listOf("Пётр"), profiles.savedNames)
        assertTrue(dialog.state.value.done)
        assertFalse(dialog.state.value.saving)
    }

    @Test
    fun writeErrorKeepsDialogOpenWithTypedName() = runTest(UnconfinedTestDispatcher()) {
        val dialog = NameDialogStore("Иван", names(), backgroundScope)
        dialog.edit("Иван Петров")
        profiles.saveFailure = Response.Failure(AppError.NetworkError("offline"))
        dialog.submit()
        assertEquals(NameDialogState("Иван Петров", failed = true), dialog.state.value)
        profiles.saveFailure = null
        dialog.submit()
        assertTrue(dialog.state.value.done)
        assertEquals(listOf("Иван Петров"), profiles.savedNames)
    }

    @Test
    fun savedNameReplacesFailedRegistrationName() = runTest(UnconfinedTestDispatcher()) {
        val names = names()
        names.beginRegistration()
        profiles.saveFailure = Response.Failure(AppError.NetworkError("offline"))
        names.completeRegistration("Иван")
        auth.usersFlow.value = User(id = "u1", isAnonymous = false, email = "a@example.org")
        auth.repositoryUserIdsFlow.value = "u1"
        assertEquals(NameSetup.Failed("u1", "Иван"), names.setup.value)
        profiles.saveFailure = null
        assertTrue(names.save("Ваня"))
        assertEquals(NameSetup.Idle, names.setup.value)
        assertEquals(listOf("Ваня"), profiles.savedNames)
    }

    @Test
    fun registrationWaitsForRepositoriesOfTheNewUser() = runTest(UnconfinedTestDispatcher()) {
        val names = names()
        names.beginRegistration()
        auth.repositoryUserIdsFlow.value = "old"
        names.completeRegistration("Иван")
        auth.usersFlow.value = User(id = "u1", isAnonymous = false)
        assertEquals(NameSetup.Saving, names.setup.value)
        assertTrue(profiles.savedNames.isEmpty())
        auth.repositoryUserIdsFlow.value = "u1"
        assertEquals(NameSetup.Idle, names.setup.value)
        assertEquals(listOf("Иван"), profiles.savedNames)
    }
}
