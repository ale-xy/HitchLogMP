package org.gmautostop.hitchlogmp.ui.profile

import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.profile_name_saved
import hitchlogmp.composeapp.generated.resources.profile_linked
import hitchlogmp.composeapp.generated.resources.profile_reissue_done
import hitchlogmp.composeapp.generated.resources.profile_reissue_failed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.gmautostop.hitchlogmp.domain.AccountCredential
import org.gmautostop.hitchlogmp.domain.AccountSession
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.LinkResult
import org.gmautostop.hitchlogmp.domain.User
import org.gmautostop.hitchlogmp.domain.model.race.InviteCodeOwner
import org.gmautostop.hitchlogmp.domain.model.race.UserProfile
import org.gmautostop.hitchlogmp.domain.repository.ProfileRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.ui.ViewState
import org.gmautostop.hitchlogmp.ui.components.UiText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    private val regular = User(
        id = "u1",
        isAnonymous = false,
        email = "ivan@example.com",
        displayName = "Иван Петров",
        providerIds = listOf(User.PROVIDER_GOOGLE),
    )
    private val anonymous = User(id = "anon", isAnonymous = true)

    private lateinit var session: FakeAccountSession
    private lateinit var profiles: FakeProfileRepository

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        session = FakeAccountSession()
        profiles = FakeProfileRepository()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(pending: Boolean = false) =
        ProfileViewModel(session, profiles, MutableStateFlow(pending))

    @Test
    fun regularAccountGetsFormattedCode() = runTest {
        session.user.value = regular
        profiles.profile.value = UserProfile(uid = "u1", displayName = "Иван Петров")
        val vm = viewModel()

        val state = vm.state.value
        assertEquals(ProfileAccount(false, "Иван Петров", "ivan@example.com", isGoogle = true), state.account)
        assertEquals("K7QF-2MXA", (state.raceCode as ViewState.Show).value)
        assertEquals(1, profiles.ensureCalls)
    }

    @Test
    fun profileWithoutNameGetsProviderNameBeforeTheCode() = runTest {
        session.user.value = regular
        profiles.profile.value = null
        viewModel()

        assertEquals(listOf("Иван Петров"), profiles.savedNames)
        assertEquals(1, profiles.ensureCalls)
    }

    @Test
    fun existingProfileNameIsNotOverwritten() = runTest {
        session.user.value = regular
        profiles.profile.value = UserProfile(uid = "u1", displayName = "Ваня")
        val vm = viewModel()

        assertTrue(profiles.savedNames.isEmpty())
        assertEquals("Ваня", vm.state.value.account?.name)
    }

    @Test
    fun anonymousAccountHasNoCode() = runTest {
        session.user.value = anonymous
        val vm = viewModel()
        val events = mutableListOf<ProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        assertEquals(ProfileAccount(isAnonymous = true), vm.state.value.account)
        assertEquals(0, profiles.ensureCalls)
        vm.onAction(ProfileAction.OnCopyCodeClick)
        assertTrue(events.isEmpty())
    }

    @Test
    fun codeErrorAndRetry() = runTest {
        session.user.value = regular
        profiles.ensureResult = Response.Failure(AppError.NetworkError("offline"))
        val vm = viewModel()
        assertIs<ViewState.Error>(vm.state.value.raceCode)

        profiles.ensureResult = Response.Success("P3WD8HZN")
        vm.onAction(ProfileAction.OnRetryCode)
        assertEquals("P3WD-8HZN", (vm.state.value.raceCode as ViewState.Show).value)
        assertEquals(2, profiles.ensureCalls)
    }

    @Test
    fun shareSendsTheFormattedCode() = runTest {
        session.user.value = regular
        val vm = viewModel()
        val events = mutableListOf<ProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        vm.onAction(ProfileAction.OnShareClick)
        assertEquals(listOf<ProfileEvent>(ProfileEvent.ShareCode("K7QF-2MXA")), events)
    }

    @Test
    fun copySendsTheCurrentlyActiveFormattedCode() = runTest {
        session.user.value = regular
        val vm = viewModel()
        val events = mutableListOf<ProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        vm.onAction(ProfileAction.OnCopyCodeClick)
        assertEquals(listOf<ProfileEvent>(ProfileEvent.CopyCode("K7QF-2MXA")), events)
    }

    @Test
    fun copyDoesNothingWithoutAReadyCode() = runTest {
        session.user.value = regular
        profiles.ensureResult = Response.Failure(AppError.NetworkError("offline"))
        val vm = viewModel()
        val events = mutableListOf<ProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        vm.onAction(ProfileAction.OnCopyCodeClick)
        assertTrue(events.isEmpty())
    }

    @Test
    fun copyDoesNothingWhileCodeIsBeingReissued() = runTest {
        session.user.value = regular
        profiles.reissueGate = CompletableDeferred()
        val vm = viewModel()
        val events = mutableListOf<ProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        vm.onAction(ProfileAction.OnReissueConfirm)
        assertTrue(vm.state.value.isReissuing)
        vm.onAction(ProfileAction.OnCopyCodeClick)
        assertTrue(events.isEmpty())

        profiles.reissueGate!!.complete(Unit)
    }

    @Test
    fun reissueAfterConfirmationShowsTheNewCode() = runTest {
        session.user.value = regular
        val vm = viewModel()
        val events = mutableListOf<ProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        vm.onAction(ProfileAction.OnReissueClick)
        assertTrue(vm.state.value.showReissueDialog)
        vm.onAction(ProfileAction.OnReissueConfirm)

        val state = vm.state.value
        assertFalse(state.showReissueDialog)
        assertFalse(state.isReissuing)
        assertEquals("P3WD-8HZN", (state.raceCode as ViewState.Show).value)
        assertEquals(1, profiles.reissueCalls)
        val message = (events.single() as ProfileEvent.ShowMessage).message as UiText.StringResourceRef
        assertEquals(Res.string.profile_reissue_done, message.id)
        assertEquals("P3WD-8HZN", message.args.single())
    }

    @Test
    fun reissueDismissDoesNothing() = runTest {
        session.user.value = regular
        val vm = viewModel()
        vm.onAction(ProfileAction.OnReissueClick)
        vm.onAction(ProfileAction.OnReissueDismiss)
        assertFalse(vm.state.value.showReissueDialog)
        assertEquals(0, profiles.reissueCalls)
    }

    @Test
    fun failedReissueKeepsTheOldCode() = runTest {
        session.user.value = regular
        profiles.reissueResult = Response.Failure(AppError.NetworkError("offline"))
        val vm = viewModel()
        val events = mutableListOf<ProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        vm.onAction(ProfileAction.OnReissueConfirm)
        assertEquals("K7QF-2MXA", (vm.state.value.raceCode as ViewState.Show).value)
        assertEquals(Res.string.profile_reissue_failed, ((events.single() as ProfileEvent.ShowMessage).message as UiText.StringResourceRef).id)
    }

    @Test
    fun linkingGoogleKeepsTheAccountAndLoadsTheCode() = runTest {
        session.user.value = anonymous
        session.linkResult = LinkResult.LINKED
        val vm = viewModel()
        val events = mutableListOf<ProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        vm.onAction(ProfileAction.OnGoogleLinkResult(idToken = "id", accessToken = "access"))

        assertEquals(listOf<AccountCredential>(AccountCredential.Google("id", "access")), session.linked)
        assertEquals(LinkDialog.None, vm.state.value.linkDialog)
        assertFalse(vm.state.value.account!!.isAnonymous)
        assertEquals("K7QF-2MXA", (vm.state.value.raceCode as ViewState.Show).value)
        assertEquals(Res.string.profile_linked, ((events.single() as ProfileEvent.ShowMessage).message as UiText.StringResourceRef).id)
    }

    @Test
    fun googleAccountInUseShowsConflictAndKeepsTheAnonymousAccount() = runTest {
        session.user.value = anonymous
        session.linkResult = LinkResult.ALREADY_IN_USE
        val vm = viewModel()

        vm.onAction(ProfileAction.OnGoogleLinkResult(idToken = "id", accessToken = null))

        assertEquals(LinkDialog.Conflict(isGoogle = true), vm.state.value.linkDialog)
        assertTrue(vm.state.value.account!!.isAnonymous)
        assertEquals(0, profiles.ensureCalls)
        vm.onAction(ProfileAction.OnLinkDialogCancel)
        assertEquals(LinkDialog.None, vm.state.value.linkDialog)
    }

    @Test
    fun googleConflictSignInGoesToTheExistingAccount() = runTest {
        session.user.value = anonymous
        session.linkResult = LinkResult.ALREADY_IN_USE
        val vm = viewModel()
        vm.onAction(ProfileAction.OnGoogleLinkResult(idToken = "id", accessToken = "a"))
        vm.onAction(ProfileAction.OnLinkSignInExisting)

        assertEquals(listOf<AccountCredential>(AccountCredential.Google("id", "a")), session.signedIn)
        assertEquals(LinkDialog.None, vm.state.value.linkDialog)
    }

    @Test
    fun googleLinkErrorOffersRetry() = runTest {
        session.user.value = anonymous
        session.linkError = RuntimeException("A network error occurred")
        val vm = viewModel()
        vm.onAction(ProfileAction.OnGoogleLinkResult(idToken = "id", accessToken = null))
        assertEquals(LinkDialog.Error(isNetwork = true), vm.state.value.linkDialog)

        session.linkError = null
        vm.onAction(ProfileAction.OnLinkRetry)
        assertEquals(LinkDialog.None, vm.state.value.linkDialog)
        assertFalse(vm.state.value.account!!.isAnonymous)
        assertEquals(2, session.linked.size)
    }

    @Test
    fun unknownLinkErrorIsNotANetworkError() = runTest {
        session.user.value = anonymous
        session.linkError = IllegalStateException("boom")
        val vm = viewModel()
        vm.onAction(ProfileAction.OnGoogleLinkResult(idToken = "id", accessToken = null))
        assertEquals(LinkDialog.Error(isNetwork = false), vm.state.value.linkDialog)
    }

    @Test
    fun cancelledGoogleSignInChangesNothing() = runTest {
        session.user.value = anonymous
        val vm = viewModel()
        vm.onAction(ProfileAction.OnGoogleLinkResult(idToken = null, accessToken = null))
        assertEquals(LinkDialog.None, vm.state.value.linkDialog)
        assertTrue(session.linked.isEmpty())
    }

    @Test
    fun googlePopupLinkKeepsAnonymousUidAndConflictRequiresExplicitSignIn() = runTest {
        session.user.value = anonymous
        session.popupLinkResult = LinkResult.ALREADY_IN_USE
        val vm = viewModel()
        vm.onAction(ProfileAction.OnGooglePopupLinkClick)
        assertEquals(LinkDialog.Conflict(isGoogle = true), vm.state.value.linkDialog)
        assertEquals("anon", session.user.value?.id)
        assertEquals(0, session.popupSignInCalls)

        vm.onAction(ProfileAction.OnLinkSignInExisting)
        assertEquals(1, session.popupSignInCalls)
    }

    @Test
    fun googlePopupCancellationAndRetryRecover() = runTest {
        session.user.value = anonymous
        session.popupLinkResult = LinkResult.CANCELLED
        val vm = viewModel()
        vm.onAction(ProfileAction.OnGooglePopupLinkClick)
        assertEquals(LinkDialog.None, vm.state.value.linkDialog)
        assertEquals("anon", session.user.value?.id)

        session.popupLinkResult = LinkResult.LINKED
        vm.onAction(ProfileAction.OnGooglePopupLinkClick)
        assertEquals(LinkDialog.None, vm.state.value.linkDialog)
        assertEquals("anon", session.user.value?.id)
        assertFalse(session.user.value!!.isAnonymous)
    }

    @Test
    fun emailAccountWithoutNameOffersToSetIt() = runTest {
        session.user.value = User(id = "u2", isAnonymous = false, email = "a@b.ru", providerIds = listOf(User.PROVIDER_PASSWORD))
        profiles.profile.value = null
        val vm = viewModel()

        val account = vm.state.value.account!!
        assertTrue(account.needsName)
        assertFalse(account.canRename)
        assertTrue(profiles.savedNames.isEmpty())
        assertEquals(1, profiles.ensureCalls)
    }

    @Test
    fun nameDialogSavesTheNameAndShowsIt() = runTest {
        session.user.value = User(id = "u2", isAnonymous = false, email = "a@b.ru", providerIds = listOf(User.PROVIDER_PASSWORD))
        profiles.profile.value = null
        val vm = viewModel()
        val events = mutableListOf<ProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        vm.onAction(ProfileAction.OnNameClick)
        assertTrue(vm.state.value.showNameDialog)
        vm.onAction(ProfileAction.OnNameChange("  Иван Петров "))
        vm.onAction(ProfileAction.OnNameSave)

        assertFalse(vm.state.value.showNameDialog)
        assertEquals(listOf("Иван Петров"), profiles.savedNames)
        assertEquals("Иван Петров", vm.state.value.account?.name)
        assertTrue(vm.state.value.account!!.canRename)
        assertEquals(Res.string.profile_name_saved, ((events.single() as ProfileEvent.ShowMessage).message as UiText.StringResourceRef).id)
    }

    @Test
    fun blankNameIsNotSaved() = runTest {
        session.user.value = regular
        val vm = viewModel()
        vm.onAction(ProfileAction.OnNameClick)
        vm.onAction(ProfileAction.OnNameChange("   "))
        vm.onAction(ProfileAction.OnNameSave)
        assertTrue(profiles.savedNames.isEmpty())
    }

    @Test
    fun emailLinkedBannerIsShownUntilDismissed() = runTest {
        session.user.value = anonymous
        val vm = viewModel()
        vm.onAction(ProfileAction.OnEmailLinked("a@b.ru"))
        assertEquals("a@b.ru", vm.state.value.linkedEmailBanner)
        vm.onAction(ProfileAction.OnBannerDismiss)
        assertNull(vm.state.value.linkedEmailBanner)
    }

    @Test
    fun logoutNeedsConfirmation() = runTest {
        session.user.value = regular
        val vm = viewModel(pending = true)
        val events = mutableListOf<ProfileEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        vm.onAction(ProfileAction.OnLogoutClick)
        assertTrue(vm.state.value.showLogoutDialog)
        assertTrue(vm.state.value.hasPendingWrites)
        assertTrue(events.isEmpty())
        vm.onAction(ProfileAction.OnLogoutConfirm)
        assertFalse(vm.state.value.showLogoutDialog)
        assertEquals(listOf<ProfileEvent>(ProfileEvent.SignOut), events)
    }

    @Test
    fun avatarInitials() {
        assertEquals("ИП", avatarInitials("Иван Петров", "ivan@example.com"))
        assertEquals("ИП", avatarInitials("  иван   петров  сидоров ", null))
        assertEquals("I", avatarInitials(null, "ivan@example.com"))
        assertEquals("", avatarInitials(" ", null))
    }

    @Test
    fun accountWithoutNameShowsNoName() {
        val account = User(id = "u2", isAnonymous = false, email = "a@b.ru", providerIds = listOf(User.PROVIDER_PASSWORD))
            .toProfileAccount(profileName = null)
        assertNull(account.name)
        assertFalse(account.isGoogle)
        assertEquals("a@b.ru", account.email)
    }

    private inner class FakeAccountSession : AccountSession {
        val user = MutableStateFlow<User?>(null)
        override val currentUser: StateFlow<User?> get() = user
        var linkResult = LinkResult.LINKED
        var linkError: Exception? = null
        var verificationResult = LinkResult.LINKED
        var popupLinkResult = LinkResult.LINKED
        var popupSignInCalls = 0
        val linked = mutableListOf<AccountCredential>()
        val signedIn = mutableListOf<AccountCredential>()

        override suspend fun linkAnonymousAccount(credential: AccountCredential): LinkResult {
            linked += credential
            linkError?.let { throw it }
            if (linkResult == LinkResult.LINKED) {
                user.value = user.value?.copy(isAnonymous = false, providerIds = listOf(User.PROVIDER_GOOGLE))
            }
            return linkResult
        }

        override suspend fun signInWith(credential: AccountCredential) {
            signedIn += credential
        }

        override suspend fun linkAnonymousWithGooglePopup(): LinkResult {
            if (popupLinkResult == LinkResult.LINKED) user.value = user.value?.copy(isAnonymous = false, providerIds = listOf(User.PROVIDER_GOOGLE))
            return popupLinkResult
        }

        override suspend fun signInWithGooglePopup() { popupSignInCalls++ }

        override suspend fun sendEmailVerification(): LinkResult = verificationResult
    }

    private class FakeProfileRepository : ProfileRepository {
        val profile = MutableStateFlow<UserProfile?>(UserProfile(uid = "u1", displayName = "Иван Петров"))
        var ensureResult: Response<String> = Response.Success("K7QF2MXA")
        var reissueResult: Response<String> = Response.Success("P3WD8HZN")
        var ensureCalls = 0
        var reissueCalls = 0
        var reissueGate: CompletableDeferred<Unit>? = null
        val savedNames = mutableListOf<String>()

        override fun observeProfile(): Flow<Response<UserProfile?>> = profile.map { Response.Success(it) }

        override fun saveDisplayName(displayName: String): Flow<Response<Unit>> {
            savedNames += displayName
            profile.value = (profile.value ?: UserProfile(uid = "u1")).copy(displayName = displayName)
            return flowOf(Response.Loading(), Response.Success(Unit))
        }

        override fun ensureInviteCode(): Flow<Response<String>> {
            ensureCalls++
            return flowOf(Response.Loading(), ensureResult)
        }

        override fun reissueInviteCode(): Flow<Response<String>> {
            reissueCalls++
            return flow {
                emit(Response.Loading())
                reissueGate?.await()
                emit(reissueResult)
            }
        }

        override fun findUserByCode(code: String): Flow<Response<InviteCodeOwner?>> = flowOf(Response.Success(null))
    }
}
