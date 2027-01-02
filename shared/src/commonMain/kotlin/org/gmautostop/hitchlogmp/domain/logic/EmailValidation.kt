package org.gmautostop.hitchlogmp.domain.logic

enum class CredentialError { EMPTY_EMAIL, INVALID_EMAIL, EMPTY_PASSWORD, WEAK_PASSWORD, PASSWORD_MISMATCH }

object EmailValidation {
    private val address = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    fun email(value: String): CredentialError? = when {
        value.isBlank() -> CredentialError.EMPTY_EMAIL
        !address.matches(value) -> CredentialError.INVALID_EMAIL
        else -> null
    }

    fun password(value: String): CredentialError? = when {
        value.isBlank() -> CredentialError.EMPTY_PASSWORD
        value.length < 6 -> CredentialError.WEAK_PASSWORD
        else -> null
    }

    fun confirmation(password: String, confirmation: String): CredentialError? =
        if (password == confirmation) null else CredentialError.PASSWORD_MISMATCH
}
