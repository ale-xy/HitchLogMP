package org.gmautostop.hitchlogmp

import cocoapods.FirebaseFirestore.FIRFirestore
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

actual suspend fun awaitFirestorePendingWrites() = suspendCancellableCoroutine { cont ->
    FIRFirestore.firestore().waitForPendingWritesWithCompletion { error ->
        if (error != null) cont.resumeWithException(Exception(error.localizedDescription))
        else cont.resume(Unit)
    }
}
