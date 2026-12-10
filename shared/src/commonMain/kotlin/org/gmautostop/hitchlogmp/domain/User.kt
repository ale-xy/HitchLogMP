package org.gmautostop.hitchlogmp.domain

data class User(
    val id: String = "",
    val isAnonymous: Boolean = true,
    val email: String? = null,
)
