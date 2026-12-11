package org.gmautostop.hitchlogmp.data.race

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import org.gmautostop.hitchlogmp.data.FirestoreFlows
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.domain.repository.RoleRepository

/** `roles/{uid}` → {organizer: bool}; the rules allow only `get` of the own document. */
internal class FirestoreRoleRepository(
    private val flows: FirestoreFlows,
) : RoleRepository {
    private val firestore = Firebase.firestore

    override fun observeIsOrganizer(): Flow<Response<Boolean>> =
        flows.authenticatedSnapshot(emptyValue = false, errorMessage = "observeIsOrganizer error") { uid ->
            firestore.collection(ROLES).document(uid).snapshots.map { snapshot ->
                snapshot.exists && snapshot.data<FirestoreRole>().organizer
            }
        }

    private companion object {
        const val ROLES = "roles"
    }
}

@Serializable
internal data class FirestoreRole(
    val organizer: Boolean = false,
)
