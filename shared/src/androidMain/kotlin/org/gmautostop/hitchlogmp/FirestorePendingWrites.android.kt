package org.gmautostop.hitchlogmp

import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await

actual suspend fun awaitFirestorePendingWrites() {
    Firebase.firestore.waitForPendingWrites().await()
}
