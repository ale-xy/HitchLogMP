package org.gmautostop.hitchlogmp

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.firestore
import dev.gitlive.firebase.firestore.ios
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSError
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(ExperimentalForeignApi::class)
actual suspend fun awaitFirestorePendingWrites() = suspendCancellableCoroutine { cont ->
    Firebase.firestore.ios.waitForPendingWritesWithCompletion { error: NSError? ->
        if (error != null) cont.resumeWithException(Exception(error.localizedDescription))
        else cont.resume(Unit)
    }
}
