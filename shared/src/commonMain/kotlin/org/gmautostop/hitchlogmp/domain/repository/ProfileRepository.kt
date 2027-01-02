package org.gmautostop.hitchlogmp.domain.repository

import kotlinx.coroutines.flow.Flow
import org.gmautostop.hitchlogmp.domain.model.race.InviteCodeOwner
import org.gmautostop.hitchlogmp.domain.model.race.UserProfile

/**
 * Own profile and invite codes (docs/RACE_SERVICE_ARCHITECTURE.md §5.1).
 * Saving a blank name, issuing, returning or replacing a code without a saved name fails with
 * [org.gmautostop.hitchlogmp.domain.AppError.ProfileNameRequired].
 * Codes need an account with a sign-in method: for an anonymous user the code operations fail
 * with [org.gmautostop.hitchlogmp.domain.AppError.AccountRequired] (rules forbid them too).
 */
interface ProfileRepository {
    /** Own profile; null when it was never saved. */
    fun observeProfile(): Flow<Response<UserProfile?>>

    /** Saves the name (also in the invite code, so arbiters see the new name). */
    fun saveDisplayName(displayName: String): Flow<Response<Unit>>

    /** Returns the existing invite code or creates one (normalized, without the dash). */
    fun ensureInviteCode(): Flow<Response<String>>

    /** Replaces the code: the old one stops working. Returns the new code. */
    fun reissueInviteCode(): Flow<Response<String>>

    /** Looks up an invite code as typed; null for an invalid or unknown code. */
    fun findUserByCode(code: String): Flow<Response<InviteCodeOwner?>>
}
