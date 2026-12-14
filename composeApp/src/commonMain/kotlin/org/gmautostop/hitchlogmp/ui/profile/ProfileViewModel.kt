package org.gmautostop.hitchlogmp.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import org.gmautostop.hitchlogmp.ui.auth.isGooglePopupCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.error_unknown
import hitchlogmp.composeapp.generated.resources.profile_linked
import hitchlogmp.composeapp.generated.resources.profile_name_saved
import hitchlogmp.composeapp.generated.resources.profile_reissue_done
import hitchlogmp.composeapp.generated.resources.profile_reissue_failed
import org.gmautostop.hitchlogmp.domain.AccountCredential
import org.gmautostop.hitchlogmp.domain.AccountSession
import org.gmautostop.hitchlogmp.domain.LinkResult
import org.gmautostop.hitchlogmp.domain.User
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.repository.ProfileRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.ui.ViewState
import org.gmautostop.hitchlogmp.ui.components.UiText
import org.lighthousegames.logging.logging

/** Header of the profile (design RcProfile / RcProfileAnon). */
data class ProfileAccount(
    val isAnonymous: Boolean,
    /** Profile name, else the provider's name; null when there is none (email accounts). */
    val name: String? = null,
    val email: String? = null,
    val isGoogle: Boolean = false,
) {
    /** Email accounts without a name: the email is the title, «Указать имя» under it. */
    val needsName: Boolean get() = !isAnonymous && !isGoogle && name == null

    /** The pencil: an email account with a name (a Google account keeps its Google name). */
    val canRename: Boolean get() = !isAnonymous && !isGoogle && name != null
}

data class ProfileState(
    /** Null until the auth state is known. */
    val account: ProfileAccount? = null,
    /** «Мой код для гонок», formatted `K7QF-2MXA`; only for regular accounts. */
    val raceCode: ViewState<String> = ViewState.Loading,
    val showReissueDialog: Boolean = false,
    val isReissuing: Boolean = false,
    /** Google linking: progress, «already in use», error. */
    val linkDialog: LinkDialog = LinkDialog.None,
    /** «Мы отправили письмо на …» after linking an email; closed with the cross. */
    val linkedEmailBanner: String? = null,
    val showNameDialog: Boolean = false,
    val nameDraft: String = "",
    val showLogoutDialog: Boolean = false,
    val hasPendingWrites: Boolean = false,
)

sealed interface ProfileAction {
    data object OnShareClick : ProfileAction
    data object OnCopyCodeClick : ProfileAction
    data object OnRetryCode : ProfileAction
    data object OnReissueClick : ProfileAction
    data object OnReissueDismiss : ProfileAction
    data object OnReissueConfirm : ProfileAction
    data object OnLinkDialogCancel : ProfileAction
    data object OnLinkRetry : ProfileAction
    data object OnLinkSignInExisting : ProfileAction
    data object OnGooglePopupLinkClick : ProfileAction
    /** An email was linked on the link screen: show the banner. */
    data class OnEmailLinked(val email: String) : ProfileAction
    data object OnBannerDismiss : ProfileAction
    data object OnNameClick : ProfileAction
    data class OnNameChange(val value: String) : ProfileAction
    data object OnNameDismiss : ProfileAction
    data object OnNameSave : ProfileAction
    /** Result of Google Sign-In: null token — cancelled or failed. */
    data class OnGoogleLinkResult(val idToken: String?, val accessToken: String?) : ProfileAction
    data object OnLogoutClick : ProfileAction
    data object OnLogoutDismiss : ProfileAction
    data object OnLogoutConfirm : ProfileAction
}

sealed interface ProfileEvent {
    /** Opens the system share sheet with the code. */
    data class ShareCode(val code: String) : ProfileEvent
    /** Copies the currently active participant code. */
    data class CopyCode(val code: String) : ProfileEvent
    data class ShowMessage(val message: UiText) : ProfileEvent
    /** The screen host signs out (resets sync state, navigates to Auth). */
    data object SignOut : ProfileEvent
}

/**
 * Profile: «Мой код для гонок» with share and reissue (§5.1); an anonymous account has no code
 * and is offered to link Google — its uid and chronicles stay.
 */
class ProfileViewModel(
    private val accountSession: AccountSession,
    private val profileRepository: ProfileRepository,
    hasPendingWrites: StateFlow<Boolean>,
) : ViewModel() {

    val state: StateFlow<ProfileState>
        field = MutableStateFlow(ProfileState())

    /** Google credential of the running / failed / conflicting link attempt (for retry and sign-in). */
    private var pendingGoogle: AccountCredential.Google? = null

    /** Which Google operation failed last: "link" or "signIn". Used by OnLinkRetry to repeat the right one. */
    private var failedGoogleOp: String? = null

    private val _events = Channel<ProfileEvent>()
    val events: Flow<ProfileEvent> = _events.receiveAsFlow()

    /** Bumped by «Повторить» to load the code again for the same account. */
    private val codeRequests = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            accountSession.currentUser.collect { user ->
                state.update { it.copy(account = user?.toProfileAccount(it.account?.name)) }
            }
        }
        viewModelScope.launch {
            hasPendingWrites.collect { pending -> state.update { it.copy(hasPendingWrites = pending) } }
        }
        viewModelScope.launch {
            accountSession.currentUser
                .distinctUntilChanged { old, new -> old?.id == new?.id && old?.isAnonymous == new?.isAnonymous }
                .collectLatest { user ->
                    if (user == null || user.isAnonymous) return@collectLatest
                    coroutineScope {
                        launch { observeProfileName(user) }
                        codeRequests.collectLatest { loadCode(user) }
                    }
                }
        }
    }

    fun onAction(action: ProfileAction) {
        when (action) {
            ProfileAction.OnShareClick -> (state.value.raceCode as? ViewState.Show)?.let { code ->
                send(ProfileEvent.ShareCode(code.value))
            }
            ProfileAction.OnCopyCodeClick -> (state.value.raceCode as? ViewState.Show)?.let { code ->
                if (!state.value.isReissuing) send(ProfileEvent.CopyCode(code.value))
            }
            ProfileAction.OnRetryCode -> codeRequests.update { it + 1 }
            ProfileAction.OnReissueClick -> state.update { it.copy(showReissueDialog = true) }
            ProfileAction.OnReissueDismiss -> state.update { it.copy(showReissueDialog = false) }
            ProfileAction.OnReissueConfirm -> reissue()
            is ProfileAction.OnGoogleLinkResult -> {
                val idToken = action.idToken
                // Cancelled or failed in the system dialog: nothing changed, back to the profile.
                if (idToken != null) linkGoogle(AccountCredential.Google(idToken, action.accessToken))
            }
            ProfileAction.OnLinkDialogCancel -> {
                pendingGoogle = null
                failedGoogleOp = null
                state.update { it.copy(linkDialog = LinkDialog.None) }
            }
            ProfileAction.OnLinkRetry -> when (failedGoogleOp) {
                "signIn" -> signInExistingGoogle()
                "link" -> linkGoogle(pendingGoogle)
                else -> Unit
            }
            ProfileAction.OnLinkSignInExisting -> signInExistingGoogle()
            ProfileAction.OnGooglePopupLinkClick -> linkGoogle(null)
            is ProfileAction.OnEmailLinked -> state.update { it.copy(linkedEmailBanner = action.email) }
            ProfileAction.OnBannerDismiss -> state.update { it.copy(linkedEmailBanner = null) }
            ProfileAction.OnNameClick ->
                state.update { it.copy(showNameDialog = true, nameDraft = it.account?.name.orEmpty()) }
            is ProfileAction.OnNameChange -> state.update { it.copy(nameDraft = action.value) }
            ProfileAction.OnNameDismiss -> state.update { it.copy(showNameDialog = false) }
            ProfileAction.OnNameSave -> saveName()
            ProfileAction.OnLogoutClick -> state.update { it.copy(showLogoutDialog = true) }
            ProfileAction.OnLogoutDismiss -> state.update { it.copy(showLogoutDialog = false) }
            ProfileAction.OnLogoutConfirm -> {
                state.update { it.copy(showLogoutDialog = false) }
                send(ProfileEvent.SignOut)
            }
        }
    }

    private suspend fun observeProfileName(user: User) {
        profileRepository.observeProfile().collect { response ->
            val data = (response as? Response.Success)?.data
            val name = data?.displayName?.takeIf { it.isNotBlank() }
            if (name != null) {
                state.update { it.copy(account = user.toProfileAccount(name)) }
            }
            // Sync invite code from profile — another device may have reissued it.
            val inviteCode = data?.inviteCode?.takeIf { it.isNotBlank() }
            if (inviteCode != null) {
                val formatted = InviteCode.format(inviteCode)
                state.update { current ->
                    (current.raceCode as? ViewState.Show)?.let { existing ->
                        if (existing.value != formatted) current.copy(raceCode = ViewState.Show(formatted)) else current
                    } ?: current
                }
            }
        }
    }

    /**
     * Shows the code, creating it on first view. Arbiters see the name stored with the code, so a
     * profile without a name first gets the provider's name (Google).
     */
    private suspend fun loadCode(user: User) {
        state.update { it.copy(raceCode = ViewState.Loading) }
        val profile = profileRepository.observeProfile().firstResult()
        val providerName = user.displayName?.trim()?.takeIf { it.isNotEmpty() }
        if (profile is Response.Success && profile.data?.displayName.isNullOrBlank() && providerName != null) {
            val saved = profileRepository.saveDisplayName(providerName).firstResult()
            if (saved is Response.Failure) log.w { "Could not save the profile name: ${saved.error}" }
        }
        val result = profileRepository.ensureInviteCode().firstResult()
        state.update { it.copy(raceCode = result.toCodeState()) }
    }

    private fun reissue() {
        if (state.value.isReissuing) return
        state.update { it.copy(showReissueDialog = false, isReissuing = true) }
        viewModelScope.launch {
            val result = profileRepository.reissueInviteCode().firstResult()
            state.update { current ->
                current.copy(
                    isReissuing = false,
                    raceCode = if (result is Response.Success) ViewState.Show(InviteCode.format(result.data)) else current.raceCode,
                )
            }
            when (result) {
                is Response.Success -> send(
                    ProfileEvent.ShowMessage(
                        UiText.StringResourceRef(Res.string.profile_reissue_done, arrayOf(InviteCode.format(result.data)))
                    )
                )
                is Response.Failure -> send(ProfileEvent.ShowMessage(UiText.StringResourceRef(Res.string.profile_reissue_failed)))
                is Response.Loading -> Unit
            }
        }
    }

    private fun linkGoogle(credential: AccountCredential.Google?) {
        if (state.value.linkDialog == LinkDialog.Progress) return
        pendingGoogle = credential
        failedGoogleOp = "link"
        state.update { it.copy(linkDialog = LinkDialog.Progress) }
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val dialog = try {
                val result = if (credential == null) accountSession.linkAnonymousWithGooglePopup()
                    else accountSession.linkAnonymousAccount(credential)
                when (result) {
                    LinkResult.CANCELLED -> {
                        failedGoogleOp = null
                        LinkDialog.None
                    }
                    LinkResult.LINKED -> {
                        pendingGoogle = null
                        failedGoogleOp = null
                        send(ProfileEvent.ShowMessage(UiText.StringResourceRef(Res.string.profile_linked)))
                        LinkDialog.None
                    }
                    LinkResult.ALREADY_IN_USE -> LinkDialog.Conflict(isGoogle = true)
                    LinkResult.ERROR -> LinkDialog.Error(isNetwork = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LinkDialog.Error(isNetwork = e.isNetworkFailure())
            }
            state.update { it.copy(linkDialog = dialog) }
        }
    }

    private fun signInExistingGoogle() {
        if (failedGoogleOp == null || state.value.linkDialog == LinkDialog.Progress) return
        val credential = pendingGoogle
        failedGoogleOp = "signIn"
        state.update { it.copy(linkDialog = LinkDialog.Progress) }
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val dialog = try {
                if (credential == null) accountSession.signInWithGooglePopup()
                else accountSession.signInWith(credential)
                pendingGoogle = null
                failedGoogleOp = null
                LinkDialog.None
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (e.isGooglePopupCancellation()) {
                    failedGoogleOp = null
                    LinkDialog.None
                } else LinkDialog.Error(isNetwork = e.isNetworkFailure())
            }
            state.update { it.copy(linkDialog = dialog) }
        }
    }



    private fun saveName() {
        val name = state.value.nameDraft.trim()
        if (name.isEmpty()) return
        state.update { it.copy(showNameDialog = false) }
        viewModelScope.launch {
            when (profileRepository.saveDisplayName(name).firstResult()) {
                is Response.Success -> send(ProfileEvent.ShowMessage(UiText.StringResourceRef(Res.string.profile_name_saved)))
                is Response.Failure -> send(ProfileEvent.ShowMessage(UiText.StringResourceRef(Res.string.error_unknown)))
                is Response.Loading -> Unit
            }
        }
    }

    private fun send(event: ProfileEvent) {
        viewModelScope.launch { _events.send(event) }
    }

    private companion object {
        val log = logging("ProfileViewModel")
    }
}

internal fun User.toProfileAccount(profileName: String?): ProfileAccount = ProfileAccount(
    isAnonymous = isAnonymous,
    name = if (isAnonymous) null else profileName ?: displayName?.takeIf { it.isNotBlank() },
    email = if (isAnonymous) null else email,
    isGoogle = User.PROVIDER_GOOGLE in providerIds,
)

/** Up to two initials for the avatar: «Иван Петров» → «ИП»; «ivan@x.ru» → «I». */
internal fun avatarInitials(name: String?, email: String?): String {
    val words = name?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }.orEmpty()
    return when {
        words.isNotEmpty() -> words.take(2).joinToString("") { it.first().uppercase() }
        !email.isNullOrBlank() -> email.trim().first().uppercase()
        else -> ""
    }
}

private suspend fun <T> Flow<Response<T>>.firstResult(): Response<T> = first { it !is Response.Loading }

private fun Response<String>.toCodeState(): ViewState<String> = when (this) {
    is Response.Success -> ViewState.Show(InviteCode.format(data))
    is Response.Failure -> ViewState.Error(error)
    is Response.Loading -> ViewState.Loading
}
