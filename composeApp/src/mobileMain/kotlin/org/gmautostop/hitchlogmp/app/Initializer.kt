package org.gmautostop.hitchlogmp.app

import com.mmk.kmpauth.google.GoogleAuthCredentials
import com.mmk.kmpauth.google.GoogleAuthProvider

object Initializer {
    /** Web OAuth client of the prod project (hitchlogmp): Google sign-in of Android release builds and iOS. */
    const val PROD_GOOGLE_SERVER_CLIENT_ID =
        "869765129540-5pmuegm08d0e77b2idbqqpfkjf7ghpuk.apps.googleusercontent.com"

    /**
     * [googleServerClientId] is the web OAuth client of the Firebase project the build talks to:
     * Android passes `BuildConfig.GOOGLE_SERVER_CLIENT_ID` (dev project in debug builds, prod in release).
     */
    fun onApplicationStart(googleServerClientId: String = PROD_GOOGLE_SERVER_CLIENT_ID) {
        GoogleAuthProvider.create(
            credentials = GoogleAuthCredentials(serverId = googleServerClientId)
        )
    }
}
