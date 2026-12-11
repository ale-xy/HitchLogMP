package org.gmautostop.hitchlogmp.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import hitchlogmp.composeapp.generated.resources.profile_link_google_in_use
import hitchlogmp.composeapp.generated.resources.profile_linked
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
import org.gmautostop.hitchlogmp.ui.auth.toAuthErrorUiText
import org.gmautostop.hitchlogmp.ui.components.UiText
import org.lighthousegames.logging.logging

/** Header of the profile (design RcProfile / RcProfileAnon). */
data class ProfileAccount(
    val isAnonymous: Boolean,
    /** Profile name, else the provider's name; null when there is none (email accounts). */
    val name: String? = null,
    val email: String? = null,
    val isGoogle: Boolean = false,
)

data class ProfileState(
    /** Null until the auth state is known. */
    val account: ProfileAccount? = null,
    /** «Мой код для гонок», formatted `K7QF-2MXA`; only for regular accounts. */
    val raceCode: ViewState<String> = ViewState.Loading,
    val showReissueDialog: Boolean = false,
    val isReissuing: Boolean = false,
    val isGoogleLinking: Boolean = false,
    val showLogoutDialog: Boolean = false,
    val hasPendingWrites: Boolean = false,
)

sealed interface ProfileAction {
    data object OnShareClick : ProfileAction
    data object OnRetryCode : ProfileAction
    data object OnReissueClick : ProfileAction
    data object OnReissueDismiss : ProfileAction
    data object OnReissueConfirm : ProfileAction
    data object OnGoogleLinkStarted : ProfileAction
    /** Result of Google Sign-In: null token — cancelled or failed. */
    data class OnGoogleLinkResult(val idToken: String?, val accessToken: String?) : ProfileAction
    data object OnLogoutClick : ProfileAction
    data object OnLogoutDismiss : ProfileAction
    data object OnLogoutConfirm : ProfileAction
}

sealed interface ProfileEvent {
    /** Opens the system share sheet with the code. */
    data class ShareCode(val code: String) : ProfileEvent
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
            ProfileAction.OnRetryCode -> codeRequests.update { it + 1 }
            ProfileAction.OnReissueClick -> state.update { it.copy(showReissueDialog = true) }
            ProfileAction.OnReissueDismiss -> state.update { it.copy(showReissueDialog = false) }
            ProfileAction.OnReissueConfirm -> reissue()
            ProfileAction.OnGoogleLinkStarted -> state.update { it.copy(isGoogleLinking = true) }
            is ProfileAction.OnGoogleLinkResult -> linkGoogle(action.idToken, action.accessToken)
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
            val name = (response as? Response.Success)?.data?.displayName?.takeIf { it.isNotBlank() }
            if (name != null) {
                state.update { it.copy(account = user.toProfileAccount(name)) }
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

    private fun linkGoogle(idToken: String?, accessToken: String?) {
        if (idToken == null) {
            // Cancelled or failed in the Google dialog: nothing changed.
            state.update { it.copy(isGoogleLinking = false) }
            return
        }
        state.update { it.copy(isGoogleLinking = true) }
        viewModelScope.launch {
            val message = try {
                when (accountSession.linkAnonymousAccount(AccountCredential.Google(idToken, accessToken))) {
                    LinkResult.LINKED -> UiText.StringResourceRef(Res.string.profile_linked)
                    // TODO(2.6): the design has no screen for «account already exists» (warning and
                    //  signing in to that account without the anonymous chronicles) — a message for now.
                    LinkResult.ALREADY_IN_USE -> UiText.StringResourceRef(Res.string.profile_link_google_in_use)
                }
            } catch (e: Exception) {
                log.e(err = e) { "Google link failed" }
                e.toAuthErrorUiText()
            }
            state.update { it.copy(isGoogleLinking = false) }
            send(ProfileEvent.ShowMessage(message))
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
