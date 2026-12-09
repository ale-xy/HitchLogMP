package org.gmautostop.hitchlogmp

/**
 * JS implementation of FirebaseConfig.
 *
 * The Firebase project is chosen at build time by `FIREBASE_ENV` (`prod` by default, `dev` for
 * the dev project `hitchlogmp-dev`), see `composeApp/webpack.config.d/firebase-env.js`.
 * Public values (authDomain, projectId, storageBucket) are from FirebasePublicConfig.
 * Secret values (apiKey, gcmSenderId) are injected at build time
 * from local.properties (local dev) or environment variables (CI/CD), for the chosen project.
 *
 * Web uses FIREBASE_WEB_API_KEY (Browser key), separate from Android's FIREBASE_API_KEY.
 */
@JsExport
actual object FirebaseConfig {
    // Build environment: "prod" or "dev" - injected at build time via webpack DefinePlugin
    private val project: FirebaseProjectConfig =
        FirebasePublicConfig.forEnvironment(js("process.env.FIREBASE_ENV || 'prod'") as String)

    // Secret - injected at build time via webpack DefinePlugin (Browser key for web)
    actual val apiKey: String
        get() = js("process.env.FIREBASE_WEB_API_KEY || ''") as String

    // Public - from shared config
    actual val authDomain: String = project.authDomain

    // Public - from shared config
    actual val projectId: String = project.projectId

    // Public - from shared config
    actual val storageBucket: String = project.storageBucket

    // Secret - injected at build time via webpack DefinePlugin
    actual val gcmSenderId: String
        get() = js("process.env.FIREBASE_GCM_SENDER_ID || ''") as String

    actual val applicationId: String
        get() = ""
}
