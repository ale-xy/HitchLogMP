package org.gmautostop.hitchlogmp.ui.auth

import hitchlogmp.composeapp.generated.resources.Res
import hitchlogmp.composeapp.generated.resources.error_empty_email
import hitchlogmp.composeapp.generated.resources.error_empty_password
import hitchlogmp.composeapp.generated.resources.error_invalid_email
import hitchlogmp.composeapp.generated.resources.error_password_too_short
import hitchlogmp.composeapp.generated.resources.error_passwords_dont_match
import org.gmautostop.hitchlogmp.domain.logic.CredentialError
import org.gmautostop.hitchlogmp.domain.logic.EmailValidation
import org.gmautostop.hitchlogmp.ui.components.UiText

fun validateEmail(email: String): UiText? = EmailValidation.email(email)?.toUiText()

fun validatePassword(password: String): UiText? = EmailValidation.password(password)?.toUiText()

fun validatePasswordsMatch(password: String, confirmPassword: String): UiText? =
    EmailValidation.confirmation(password, confirmPassword)?.toUiText()

private fun CredentialError.toUiText(): UiText = UiText.StringResourceRef(
    when (this) {
        CredentialError.EMPTY_EMAIL -> Res.string.error_empty_email
        CredentialError.INVALID_EMAIL -> Res.string.error_invalid_email
        CredentialError.EMPTY_PASSWORD -> Res.string.error_empty_password
        CredentialError.WEAK_PASSWORD -> Res.string.error_password_too_short
        CredentialError.PASSWORD_MISMATCH -> Res.string.error_passwords_dont_match
    }
)
