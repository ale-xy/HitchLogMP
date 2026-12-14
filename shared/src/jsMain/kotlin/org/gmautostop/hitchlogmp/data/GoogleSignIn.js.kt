package org.gmautostop.hitchlogmp.data

import dev.gitlive.firebase.auth.externals.GoogleAuthProvider
import dev.gitlive.firebase.auth.externals.signInWithPopup
import dev.gitlive.firebase.auth.js
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlin.js.Promise
import org.gmautostop.hitchlogmp.domain.LinkResult

@JsModule("firebase/auth")
@JsNonModule
private external object FirebaseAuthJs {
    fun linkWithPopup(user: dynamic, provider: dynamic): Promise<dynamic>
}

suspend fun AuthService.signInWithGooglePopup() {
    signInWithPopup(auth.js, GoogleAuthProvider()).await()
}

suspend fun AuthService.linkAnonymousWithGooglePopup(): LinkResult {
    val user = checkNotNull(auth.currentUser)
    check(user.isAnonymous) { "Only an anonymous account can be converted" }
    val uid = user.uid
    try {
        FirebaseAuthJs.linkWithPopup(checkNotNull(auth.js.currentUser), GoogleAuthProvider()).await()
    } catch (error: dynamic) {
        if (error is CancellationException) throw error
        return googlePopupLinkResultForCode(error.code as? String)
            ?: throw IllegalStateException(error.message as? String ?: "Google linking failed")
    }
    val linked = checkNotNull(auth.currentUser)
    check(linked.uid == uid && !linked.isAnonymous)
    publishLinkedUser(linked)
    return LinkResult.LINKED
}
