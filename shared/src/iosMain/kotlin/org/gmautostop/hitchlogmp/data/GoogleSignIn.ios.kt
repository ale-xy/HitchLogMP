package org.gmautostop.hitchlogmp.data

import dev.gitlive.firebase.auth.FirebaseAuth
import org.gmautostop.hitchlogmp.domain.LinkResult

internal actual suspend fun signInWithGooglePopup(auth: FirebaseAuth) {
    error("Google popup sign-in is only supported on web")
}

internal actual suspend fun linkAnonymousWithGooglePopup(auth: FirebaseAuth): LinkResult =
    error("Google popup linking is only supported on web")
