package org.gmautostop.hitchlogmp.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.error_password_too_short
import hitchlogmp.composeapp.generated.resources.error_passwords_dont_match
import hitchlogmp.composeapp.generated.resources.link_email_error_email
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.domain.AccountCredential
import org.gmautostop.hitchlogmp.domain.AccountSession
import org.gmautostop.hitchlogmp.domain.LinkResult
import org.gmautostop.hitchlogmp.ui.components.UiText
import org.lighthousegames.logging.logging

data class LinkEmailState(
    val email: String = "",
    val password: String = "",
    val confirm: String = "",
    val emailError: UiText? = null,
    val passwordError: UiText? = null,
    val confirmError: UiText? = null,
    val isSending: Boolean = false,
    val dialog: LinkDialog = LinkDialog.None,
) {
    /** Design: «Привязать» is active when all three fields are filled. */
    val isSubmitEnabled: Boolean
        get() = email.isNotBlank() && password.isNotEmpty() && confirm.isNotEmpty() && !isSending
}

sealed interface LinkEmailAction {
    data class OnEmailChange(val value: String) : LinkEmailAction
    data class OnPasswordChange(val value: String) : LinkEmailAction
    data class OnConfirmChange(val value: String) : LinkEmailAction
    data object OnSubmit : LinkEmailAction
    /** Conflict: «Указать другой email» — clears the email field. */
    data object OnOtherEmail : LinkEmailAction
    /** Conflict: «Войти в существующий аккаунт». */
    data object OnSignInExisting : LinkEmailAction
    data object OnDialogCancel : LinkEmailAction
    data object OnRetry : LinkEmailAction
}

sealed interface LinkEmailEvent {
    /** Linked; the verification email was sent to [email]. */
    data class Linked(val email: String) : LinkEmailEvent
    data object SignedIn : LinkEmailEvent
}

/** «Привязать email» (design RcAccountLinkEmail): email + password for an anonymous account. */
class LinkEmailViewModel(private val accountSession: AccountSession) : ViewModel() {

    val state: StateFlow<LinkEmailState>
        field = MutableStateFlow(LinkEmailState())

    private val _events = Channel<LinkEmailEvent>()
    val events: Flow<LinkEmailEvent> = _events.receiveAsFlow()

    fun onAction(action: LinkEmailAction) {
        when (action) {
            is LinkEmailAction.OnEmailChange -> state.update { it.copy(email = action.value, emailError = null) }
            is LinkEmailAction.OnPasswordChange -> state.update { it.copy(password = action.value, passwordError = null) }
            is LinkEmailAction.OnConfirmChange -> state.update { it.copy(confirm = action.value, confirmError = null) }
            LinkEmailAction.OnSubmit -> submit()
            LinkEmailAction.OnOtherEmail -> state.update { it.copy(email = "", dialog = LinkDialog.None) }
            LinkEmailAction.OnSignInExisting -> signInExisting()
            LinkEmailAction.OnDialogCancel -> state.update { it.copy(dialog = LinkDialog.None) }
            LinkEmailAction.OnRetry -> {
                state.update { it.copy(dialog = LinkDialog.None) }
                link()
            }
        }
    }

    private fun submit() {
        val s = state.value
        if (!s.isSubmitEnabled) return
        val emailError = if (!s.email.trim().matches(EMAIL)) UiText.StringResourceRef(Res.string.link_email_error_email) else null
        val passwordError = if (s.password.length < 6) UiText.StringResourceRef(Res.string.error_password_too_short) else null
        val confirmError = if (s.password != s.confirm) UiText.StringResourceRef(Res.string.error_passwords_dont_match) else null
        state.update { it.copy(emailError = emailError, passwordError = passwordError, confirmError = confirmError) }
        if (emailError == null && passwordError == null && confirmError == null) link()
    }

    private fun credential(): AccountCredential.EmailPassword =
        state.value.let { AccountCredential.EmailPassword(it.email.trim(), it.password) }

    private fun link() {
        if (state.value.isSending) return
        val credential = credential()
        state.update { it.copy(isSending = true) }
        viewModelScope.launch {
            val dialog = try {
                when (accountSession.linkAnonymousAccount(credential)) {
                    LinkResult.LINKED -> {
                        _events.send(LinkEmailEvent.Linked(credential.email))
                        LinkDialog.None
                    }
                    LinkResult.ALREADY_IN_USE -> LinkDialog.Conflict(isGoogle = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LinkDialog.Error(isNetwork = e.isNetworkFailure())
            }
            state.update { it.copy(isSending = false, dialog = dialog) }
        }
    }

    private fun signInExisting() {
        val credential = credential()
        state.update { it.copy(isSending = true, dialog = LinkDialog.None) }
        viewModelScope.launch {
            val dialog = try {
                accountSession.signInWith(credential)
                _events.send(LinkEmailEvent.SignedIn)
                LinkDialog.None
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LinkDialog.Error(isNetwork = e.isNetworkFailure())
            }
            state.update { it.copy(isSending = false, dialog = dialog) }
        }
    }

    private companion object {
        val log = logging("LinkEmailViewModel")
        val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    }
}
