package org.gmautostop.hitchlogmp.data.race

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.DocumentReference
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.gmautostop.hitchlogmp.data.FirestoreFlows
import org.gmautostop.hitchlogmp.data.ProfileNameRequiredException
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.model.race.InviteCodeOwner
import org.gmautostop.hitchlogmp.domain.model.race.UserProfile
import org.gmautostop.hitchlogmp.domain.repository.ProfileRepository
import org.gmautostop.hitchlogmp.domain.repository.Response

/**
 * `users/{uid}` (owner only) and `userCodes/{code}` → {uid, displayName} (get by code).
 * Code writes wait for the server: a code must really be taken before it is shown to share.
 */
internal class FirestoreProfileRepository(
    private val flows: FirestoreFlows,
) : ProfileRepository {
    private val firestore = Firebase.firestore

    private fun userRef(uid: String): DocumentReference = firestore.collection(USERS).document(uid)
    private fun codeRef(code: String): DocumentReference = firestore.collection(USER_CODES).document(code)

    override fun observeProfile(): Flow<Response<UserProfile?>> =
        flows.authenticatedSnapshot<UserProfile?>(emptyValue = null, errorMessage = "observeProfile error") { uid ->
            userRef(uid).snapshots.map { snapshot ->
                if (snapshot.exists) snapshot.data<FirestoreUserProfile>().toUserProfile(uid) else null
            }
        }

    override fun saveDisplayName(displayName: String) = flows.repositoryFlow(isWrite = true) {
        val uid = flows.requireAuth()
        val name = requiredProfileName(displayName)
        val profile = readProfile(uid)
        var batch = firestore.batch()
            .set(userRef(uid), FirestoreUserProfile(displayName = name, inviteCode = profile?.inviteCode))
        profile?.inviteCode?.let { code ->
            batch = batch.set(codeRef(code), FirestoreUserCode(uid = uid, displayName = name))
        }
        batch.commit()
    }

    override fun ensureInviteCode() = inviteCode(replace = false)

    override fun reissueInviteCode() = inviteCode(replace = true)

    private fun inviteCode(replace: Boolean) = flows.repositoryFlow(isWrite = true) {
        val uid = flows.requireAccount().id
        val profile = readProfile(uid)
        val name = requiredProfileName(profile?.displayName)
        val oldCode = profile?.inviteCode
        if (!replace && oldCode != null && ownsCode(uid, oldCode)) oldCode
        else issueCode(uid, name, oldCode)
    }

    override fun findUserByCode(code: String) = flows.repositoryFlow {
        flows.requireAccount()
        val normalized = InviteCode.normalize(code) ?: return@repositoryFlow null
        val snapshot = codeRef(normalized).get()
        if (snapshot.exists) snapshot.data<FirestoreUserCode>().toOwner() else null
    }

    private suspend fun readProfile(uid: String): UserProfile? {
        val snapshot = userRef(uid).get()
        return if (snapshot.exists) snapshot.data<FirestoreUserProfile>().toUserProfile(uid) else null
    }

    private suspend fun ownsCode(uid: String, code: String): Boolean {
        val snapshot = codeRef(code).get()
        return snapshot.exists && snapshot.data<FirestoreUserCode>().uid == uid
    }

    /** Takes a free code, drops [oldCode] (if it is ours) and stores the new one in the profile, in one batch. */
    private suspend fun issueCode(uid: String, name: String, oldCode: String?): String {
        val code = freeCode()
        var batch = firestore.batch()
        if (oldCode != null && oldCode != code && ownsCode(uid, oldCode)) {
            batch = batch.delete(codeRef(oldCode))
        }
        batch = batch
            .set(codeRef(code), FirestoreUserCode(uid = uid, displayName = name))
            .set(userRef(uid), FirestoreUserProfile(displayName = name, inviteCode = code))
        batch.commit()
        return code
    }

    /** A random code nobody has. Collisions are practically impossible (31^8), retried anyway. */
    private suspend fun freeCode(): String {
        repeat(MAX_ATTEMPTS) {
            val code = InviteCode.generate()
            if (!codeRef(code).get().exists) return code
        }
        error("Could not find a free invite code")
    }

    private companion object {
        const val USERS = "users"
        const val USER_CODES = "userCodes"
        const val MAX_ATTEMPTS = 5
    }
}

internal fun requiredProfileName(value: String?): String =
    value?.trim()?.takeIf { it.isNotEmpty() } ?: throw ProfileNameRequiredException()
