package org.gmautostop.hitchlogmp.ui.profile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.gmautostop.hitchlogmp.domain.AccountCredential
import org.gmautostop.hitchlogmp.domain.AccountSession
import org.gmautostop.hitchlogmp.domain.LinkResult
import org.gmautostop.hitchlogmp.domain.User
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LinkEmailViewModelTest {

    private lateinit var session: FakeSession

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        session = FakeSession()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun LinkEmailViewModel.fill(email: String = "ivan@mail.ru", password: String = "hitch2027", confirm: String = password) {
        onAction(LinkEmailAction.OnEmailChange(email))
        onAction(LinkEmailAction.OnPasswordChange(password))
        onAction(LinkEmailAction.OnConfirmChange(confirm))
    }

    @Test
    fun submitIsEnabledWhenAllFieldsAreFilled() {
        val vm = LinkEmailViewModel(session)
        assertFalse(vm.state.value.isSubmitEnabled)
        vm.onAction(LinkEmailAction.OnEmailChange("a"))
        vm.onAction(LinkEmailAction.OnPasswordChange("b"))
        assertFalse(vm.state.value.isSubmitEnabled)
        vm.onAction(LinkEmailAction.OnConfirmChange("c"))
        assertTrue(vm.state.value.isSubmitEnabled)
    }

    @Test
    fun invalidFieldsShowErrorsAndEditingClearsThem() {
        val vm = LinkEmailViewModel(session)
        vm.fill(email = "ivan@mail", password = "12345", confirm = "123456")
        vm.onAction(LinkEmailAction.OnSubmit)

        val s = vm.state.value
        assertNotNull(s.emailError)
        assertNotNull(s.passwordError)
        assertNotNull(s.confirmError)
        assertTrue(session.linked.isEmpty())

        vm.onAction(LinkEmailAction.OnEmailChange("ivan@mail.ru"))
        assertNull(vm.state.value.emailError)
        assertNotNull(vm.state.value.passwordError)
    }

    @Test
    fun successSendsLinkedEventWithTheEmail() = runTest {
        val vm = LinkEmailViewModel(session)
        val events = mutableListOf<LinkEmailEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        vm.fill()
        vm.onAction(LinkEmailAction.OnSubmit)

        assertEquals(listOf<AccountCredential>(AccountCredential.EmailPassword("ivan@mail.ru", "hitch2027")), session.linked)
        assertEquals(listOf<LinkEmailEvent>(LinkEmailEvent.Linked("ivan@mail.ru")), events)
        assertFalse(vm.state.value.isSending)
    }

    @Test
    fun conflictOtherEmailClearsOnlyTheEmail() {
        session.linkResult = LinkResult.ALREADY_IN_USE
        val vm = LinkEmailViewModel(session)
        vm.fill()
        vm.onAction(LinkEmailAction.OnSubmit)
        assertEquals(LinkDialog.Conflict(isGoogle = false), vm.state.value.dialog)

        vm.onAction(LinkEmailAction.OnOtherEmail)
        assertEquals("", vm.state.value.email)
        assertEquals("hitch2027", vm.state.value.password)
        assertEquals(LinkDialog.None, vm.state.value.dialog)
    }

    @Test
    fun conflictSignInToExistingAccount() = runTest {
        session.linkResult = LinkResult.ALREADY_IN_USE
        val vm = LinkEmailViewModel(session)
        val events = mutableListOf<LinkEmailEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        vm.fill()
        vm.onAction(LinkEmailAction.OnSubmit)
        vm.onAction(LinkEmailAction.OnSignInExisting)

        assertEquals(listOf<AccountCredential>(AccountCredential.EmailPassword("ivan@mail.ru", "hitch2027")), session.signedIn)
        assertEquals(listOf<LinkEmailEvent>(LinkEmailEvent.SignedIn), events)
    }

    @Test
    fun networkErrorThenRetry() {
        session.error = RuntimeException("Network error")
        val vm = LinkEmailViewModel(session)
        vm.fill()
        vm.onAction(LinkEmailAction.OnSubmit)
        assertEquals(LinkDialog.Error(isNetwork = true), vm.state.value.dialog)
        assertFalse(vm.state.value.isSending)

        session.error = null
        vm.onAction(LinkEmailAction.OnRetry)
        assertEquals(LinkDialog.None, vm.state.value.dialog)
        assertEquals(2, session.linked.size)
    }

    private class FakeSession : AccountSession {
        override val currentUser: StateFlow<User?> = MutableStateFlow(User(id = "anon", isAnonymous = true))
        var linkResult = LinkResult.LINKED
        var error: Exception? = null
        var verificationResult = LinkResult.LINKED
        val linked = mutableListOf<AccountCredential>()
        val signedIn = mutableListOf<AccountCredential>()

        override suspend fun linkAnonymousAccount(credential: AccountCredential): LinkResult {
            linked += credential
            error?.let { throw it }
            return linkResult
        }

        override suspend fun signInWith(credential: AccountCredential) {
            signedIn += credential
        }

        override suspend fun sendEmailVerification(): LinkResult = verificationResult
    }
}
