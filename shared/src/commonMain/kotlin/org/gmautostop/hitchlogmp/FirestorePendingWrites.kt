package org.gmautostop.hitchlogmp

/** Suspends until the server has acknowledged all locally pending Firestore writes. */
expect suspend fun awaitFirestorePendingWrites()
