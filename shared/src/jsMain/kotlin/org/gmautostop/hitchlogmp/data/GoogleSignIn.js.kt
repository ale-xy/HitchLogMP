package org.gmautostop.hitchlogmp.data

import dev.gitlive.firebase.auth.FirebaseAuth
import dev.gitlive.firebase.auth.externals.GoogleAuthProvider
import dev.gitlive.firebase.auth.externals.signInWithPopup
import dev.gitlive.firebase.auth.js
import kotlinx.coroutines.await
import kotlin.js.Promise
import org.gmautostop.hitchlogmp.domain.LinkResult

@JsModule("firebase/auth")
@JsNonModule
private external object FirebaseAuthJs {
    fun linkWithPopup(user: dynamic, provider: dynamic): Promise<dynamic>
}

internal actual suspend fun signInWithGooglePopup(auth: FirebaseAuth) {
    signInWithPopup(auth.js, GoogleAuthProvider()).await()
}

internal actual suspend fun linkAnonymousWithGooglePopup(auth: FirebaseAuth): LinkResult {
    val user = auth.js.currentUser ?: error("Not signed in")
    return try {
        FirebaseAuthJs.linkWithPopup(user, GoogleAuthProvider()).await()
        LinkResult.LINKED
    } catch (error: dynamic) {
        googlePopupLinkResultForCode(error.code as? String)
            ?: throw IllegalStateException(error.message as? String ?: "Google linking failed")
    }
}
