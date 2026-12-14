package org.gmautostop.hitchlogmp.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.data.AuthService
import org.gmautostop.hitchlogmp.domain.User
import org.gmautostop.hitchlogmp.ui.components.UiText
import org.lighthousegames.logging.logging

data class AuthState(
    val currentUser: User? = null,
    val isGoogleLoading: Boolean = false,
    val isAppleLoading: Boolean = false,
    val isAnonymousLoading: Boolean = false,
    val showAnonymousWarningDialog: Boolean = false
) {
    val isAuthenticated: Boolean get() = currentUser != null
}

sealed interface AuthAction {
    data object OnEmailLoginClick : AuthAction
    data object OnGoogleLoginClick : AuthAction
    data object OnGoogleLoginSuccess : AuthAction
    data object OnGoogleLoginCancelled : AuthAction
    data class OnGoogleLoginError(val message: UiText) : AuthAction
    data object OnAppleLoginClick : AuthAction
    data object OnAnonymousLoginClick : AuthAction
    data object OnDismissAnonymousWarningDialog : AuthAction
    data object OnConfirmAnonymousLogin : AuthAction
}

sealed interface AuthEvent {
    data object NavigateToLogList : AuthEvent
    data object NavigateToEmailLogin : AuthEvent
    data class ShowError(val error: UiText) : AuthEvent
}

class AuthViewModel(
    private val authService: AuthService
) : ViewModel() {

    private val log = logging()

    private val _state = MutableStateFlow(AuthState())
    val state: StateFlow<AuthState>
        field = _state

    private val _events = Channel<AuthEvent>()
    val events = _events.receiveAsFlow()

    init {
        // Observe current user from AuthService
        viewModelScope.launch {
            authService.currentUser.collect { user ->
                _state.update { it.copy(currentUser = user) }
            }
        }
    }

    fun onAction(action: AuthAction) {
        when (action) {
            is AuthAction.OnEmailLoginClick -> {
                viewModelScope.launch {
                    _events.send(AuthEvent.NavigateToEmailLogin)
                }
            }
            is AuthAction.OnGoogleLoginClick -> {
                _state.update { it.copy(isGoogleLoading = true) }
            }
            AuthAction.OnGoogleLoginSuccess -> finishGoogleLogin(AuthEvent.NavigateToLogList)
            AuthAction.OnGoogleLoginCancelled -> finishGoogleLogin(null)
            is AuthAction.OnGoogleLoginError -> finishGoogleLogin(AuthEvent.ShowError(action.message))
            is AuthAction.OnAppleLoginClick -> {
                // TODO: Implement Apple login
//                _state.update { it.copy(isAppleLoading = true) }
            }
            is AuthAction.OnAnonymousLoginClick -> {
                _state.update { it.copy(showAnonymousWarningDialog = true) }
            }
            is AuthAction.OnDismissAnonymousWarningDialog -> {
                _state.update { it.copy(showAnonymousWarningDialog = false) }
            }
            is AuthAction.OnConfirmAnonymousLogin -> {
                _state.update { it.copy(showAnonymousWarningDialog = false) }
                handleAnonymousLogin()
            }
        }
    }

    private fun finishGoogleLogin(event: AuthEvent?) {
        _state.update { it.copy(isGoogleLoading = false) }
        if (event != null) viewModelScope.launch { _events.send(event) }
    }

    private fun handleAnonymousLogin() {
        _state.update { it.copy(isAnonymousLoading = true) }
        viewModelScope.launch {
            try {
                authService.signInAnonymously()
                _state.update { it.copy(isAnonymousLoading = false) }
                _events.send(AuthEvent.NavigateToLogList)
            } catch (e: Exception) {
                log.e(err = e) { "Anonymous login failed" }
                _state.update { it.copy(isAnonymousLoading = false) }
                _events.send(AuthEvent.ShowError(e.toAuthErrorUiText()))
            }
        }
    }
}
