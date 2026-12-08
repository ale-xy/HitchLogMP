package org.gmautostop.hitchlogmp

actual suspend fun awaitFirestorePendingWrites() {
    // GitLive Firebase SDK handles this automatically on JS
    // Note: waitForPendingWrites() is not available in GitLive SDK
    // The JS SDK automatically handles pending writes
}
