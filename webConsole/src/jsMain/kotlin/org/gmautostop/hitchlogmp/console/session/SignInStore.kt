package org.gmautostop.hitchlogmp.console.session

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.console.access.AccountNameStore
import org.gmautostop.hitchlogmp.domain.logic.CredentialError
import org.gmautostop.hitchlogmp.domain.logic.EmailValidation

enum class SignInError {
    /** Registration needs a name (trimmed, not blank). */
    EmptyName,
    EmailTaken,
    WeakPassword,
    PasswordMismatch,
    EmptyEmail,
    EmptyPassword,
    InvalidEmail,
    InvalidCredentials,
    UserDisabled,
    TooManyRequests,
    Network,
    OperationNotAllowed,
    /** The project's API key or authorized domains don't allow this site: a setup problem, not the user's. */
    SiteNotAllowed,
    /** The user closed the Google popup or another popup replaced it: not shown. */
    Cancelled,
    PopupBlocked,
    /** The email is registered with another sign-in method. */
    AccountExistsWithOtherMethod,
    Unknown,
}

data class SignInFormState(
    val email: String = "",
    /** Registration only: the organizer sees it when assigning by code. */
    val name: String = "",
    val password: String = "",
    val registering: Boolean = false,
    val confirmation: String = "",
    val inProgress: Boolean = false,
    val error: SignInError? = null,
)

private val authCodeRegex = Regex("auth/[a-z0-9-]+")

/**
 * Maps a Firebase Auth error to [SignInError]. GitLive's JS SDK puts the Firebase error code
 * (`auth/invalid-credential`, ...) into the exception message: `"<code>: <firebase message>"`.
 */
fun signInErrorOf(error: Throwable): SignInError =
    signInErrorFromCode(error.message?.let { authCodeRegex.find(it)?.value })

fun signInErrorFromCode(code: String?): SignInError = when (code) {
    "auth/invalid-credential",
    "auth/invalid-login-credentials",
    "auth/wrong-password",
    "auth/user-not-found" -> SignInError.InvalidCredentials
    "auth/email-already-in-use" -> SignInError.EmailTaken
    "auth/weak-password", "auth/password-does-not-meet-requirements" -> SignInError.WeakPassword
    "auth/invalid-email" -> SignInError.InvalidEmail
    "auth/user-disabled" -> SignInError.UserDisabled
    "auth/too-many-requests" -> SignInError.TooManyRequests
    "auth/network-request-failed", "auth/timeout" -> SignInError.Network
    "auth/operation-not-allowed" -> SignInError.OperationNotAllowed
    // API key referrer/API restrictions (HTTP 403) and unauthorized domains
    "auth/permission-denied-on-the-service",
    "auth/api-key-service-blocked",
    "auth/unauthorized-domain" -> SignInError.SiteNotAllowed
    "auth/popup-closed-by-user", "auth/cancelled-popup-request", "auth/user-cancelled" -> SignInError.Cancelled
    "auth/popup-blocked" -> SignInError.PopupBlocked
    "auth/account-exists-with-different-credential" -> SignInError.AccountExistsWithOtherMethod
    else ->
        if (code?.startsWith("auth/requests-from-referer") == true) SignInError.SiteNotAllowed
        else SignInError.Unknown
}

/** Sign-in form: email/password or Google, validation, the request and its error. */
class SignInStore(
    private val auth: ConsoleAuth,
    private val names: AccountNameStore,
    private val scope: CoroutineScope,
) {
    val state: StateFlow<SignInFormState>
        field = MutableStateFlow(SignInFormState())

    fun onNameChange(name: String) = state.update { it.copy(name = name, error = null) }

    fun onEmailChange(email: String) = state.update { it.copy(email = email, error = null) }

    fun onPasswordChange(password: String) = state.update { it.copy(password = password, error = null) }

    fun onConfirmationChange(value: String) = state.update { it.copy(confirmation = value, error = null) }

    fun toggleRegistration() = state.update {
        if (it.inProgress) it else SignInFormState(email = it.email, name = it.name, registering = !it.registering)
    }

    fun submit() {
        val form = state.value
        if (form.inProgress) return
        val email = form.email.trim()
        val name = form.name.trim()
        val validationError = if (form.registering) {
            if (name.isEmpty()) {
                state.update { it.copy(error = SignInError.EmptyName) }
                return
            }
            val error = EmailValidation.email(email)
                ?: EmailValidation.password(form.password)
                ?: EmailValidation.confirmation(form.password, form.confirmation)
            when (error) {
                CredentialError.EMPTY_EMAIL -> SignInError.EmptyEmail
                CredentialError.INVALID_EMAIL -> SignInError.InvalidEmail
                CredentialError.EMPTY_PASSWORD -> SignInError.EmptyPassword
                CredentialError.WEAK_PASSWORD -> SignInError.WeakPassword
                CredentialError.PASSWORD_MISMATCH -> SignInError.PasswordMismatch
                null -> null
            }
        } else {
            when {
                email.isEmpty() -> SignInError.EmptyEmail
                form.password.isEmpty() -> SignInError.EmptyPassword
                else -> null
            }
        }
        if (validationError != null) {
            state.update { it.copy(error = validationError) }
            return
        }

        request(keepEmail = email) {
            if (form.registering) register(email, form.password, name)
            else auth.signIn(email, form.password)
        }
    }

    fun signInWithGoogle() {
        if (state.value.inProgress) return
        request(keepEmail = state.value.email) { auth.signInWithGoogle() }
    }

    /** The name is saved right after the session exists and before the first code (3.17 p. 3). */
    private suspend fun register(email: String, password: String, name: String) {
        names.beginRegistration()
        try {
            auth.register(email, password)
        } catch (e: Throwable) {
            names.cancelRegistration()
            throw e
        }
        names.completeRegistration(name)
    }

    private fun request(keepEmail: String, signIn: suspend () -> Unit) {
        state.update { it.copy(inProgress = true, error = null) }
        scope.launch {
            try {
                signIn()
                // Session state switches the screen; clear the password so it is not kept in memory.
                state.update { SignInFormState(email = keepEmail) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val error = signInErrorOf(e).takeIf { it != SignInError.Cancelled }
                state.update {
                    if (it.registering) {
                        SignInFormState(email = keepEmail, name = it.name, registering = true, error = error)
                    }
                    else it.copy(inProgress = false, error = error)
                }
            }
        }
    }
}
