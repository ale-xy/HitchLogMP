package org.gmautostop.hitchlogmp.domain

data class User(
    val id: String = "",
    val isAnonymous: Boolean = true,
    val email: String? = null,
    /** Name from the sign-in provider (Google); null for email and anonymous accounts. */
    val displayName: String? = null,
    /** Sign-in methods of the account ([PROVIDER_GOOGLE], [PROVIDER_PASSWORD]); empty for anonymous. */
    val providerIds: List<String> = emptyList(),
) {
    companion object {
        const val PROVIDER_GOOGLE = "google.com"
        const val PROVIDER_PASSWORD = "password"
    }
}
