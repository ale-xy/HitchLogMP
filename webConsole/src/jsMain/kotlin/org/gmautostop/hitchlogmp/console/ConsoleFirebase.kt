package org.gmautostop.hitchlogmp.console

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.FirebaseOptions
import dev.gitlive.firebase.initialize
import org.gmautostop.hitchlogmp.FirebasePublicConfig

/**
 * Firebase project of the console, same scheme as the web app (:composeApp):
 * - `FIREBASE_ENV=prod|dev` at build time picks the project (default prod);
 * - public values come from [FirebasePublicConfig] (:shared);
 * - secrets (Browser API key, sender id) are injected at build time by webpack DefinePlugin from
 *   `local.properties` (`firebase.*` / `firebase.dev.*`) or the environment (CI),
 *   see `scripts/web/firebase-env.js`. They are never in the source code.
 */
object ConsoleFirebase {
    val environment: String = js("process.env.FIREBASE_ENV || 'prod'") as String

    private val apiKey: String = js("process.env.FIREBASE_WEB_API_KEY || ''") as String
    private val gcmSenderId: String = js("process.env.FIREBASE_GCM_SENDER_ID || ''") as String

    fun initialize() {
        val project = FirebasePublicConfig.forEnvironment(environment)
        if (apiKey.isEmpty()) {
            console.error(
                "Firebase API key is empty: add firebase.${if (environment == "dev") "dev." else ""}webApiKey " +
                    "to local.properties or set FIREBASE_WEB_API_KEY, then rebuild."
            )
        }
        Firebase.initialize(
            options = FirebaseOptions(
                apiKey = apiKey,
                authDomain = project.authDomain,
                projectId = project.projectId,
                storageBucket = project.storageBucket,
                gcmSenderId = gcmSenderId,
                applicationId = "",
            )
        )
    }
}
