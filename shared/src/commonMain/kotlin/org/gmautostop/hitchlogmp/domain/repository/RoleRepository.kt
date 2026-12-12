package org.gmautostop.hitchlogmp.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Global roles of the signed-in user (`roles/{uid}`, docs/RACE_SERVICE_ARCHITECTURE.md §1, §5.9).
 * Read-only for clients: roles are set in the Firebase Console or via the Admin SDK.
 */
interface RoleRepository {
    /** Whether the user is an organizer (may create races). False when signed out or without a role document. */
    fun observeIsOrganizer(): Flow<Response<Boolean>>
}
