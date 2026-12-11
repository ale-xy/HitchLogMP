package org.gmautostop.hitchlogmp.domain.model.race

/** Own profile (`users/{uid}`, owner only). [inviteCode] — normalized code without the dash. */
data class UserProfile(
    val uid: String = "",
    val displayName: String = "",
    val inviteCode: String? = null,
)

/** Result of looking up an invite code (`userCodes/{code}`): the account and its name for checking. */
data class InviteCodeOwner(
    val uid: String,
    val displayName: String,
)
