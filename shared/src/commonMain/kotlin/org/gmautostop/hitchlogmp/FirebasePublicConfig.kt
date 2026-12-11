package org.gmautostop.hitchlogmp

/**
 * Public values of one Firebase project. They only identify the project and are safe to commit.
 */
class FirebaseProjectConfig(
    val authDomain: String,
    val projectId: String,
    val storageBucket: String,
)

/**
 * Public Firebase configuration values.
 * These are safe to commit to git as they only identify the project.
 *
 * Two projects: `prod` (`hitchlogmp`, branch `master`) and `dev` (`hitchlogmp-dev`, branch `develop`).
 * The web build picks one by `FIREBASE_ENV` (see `composeApp/webpack.config.d/firebase-env.js`);
 * Android reads its project from google-services.json (debug builds: dev, if
 * composeApp/src/debug/google-services.json exists); iOS uses prod.
 *
 * Secret values (apiKey, gcmSenderId, applicationId) are stored separately:
 * - Local dev: local.properties
 * - CI/CD: GitHub Secrets
 */
object FirebasePublicConfig {
    const val AUTH_DOMAIN = "hitchlogmp.firebaseapp.com"
    const val PROJECT_ID = "hitchlogmp"
    const val STORAGE_BUCKET = "hitchlogmp.firebasestorage.app"

    val prod = FirebaseProjectConfig(
        authDomain = AUTH_DOMAIN,
        projectId = PROJECT_ID,
        storageBucket = STORAGE_BUCKET,
    )

    val dev = FirebaseProjectConfig(
        authDomain = "hitchlogmp-dev.firebaseapp.com",
        projectId = "hitchlogmp-dev",
        storageBucket = "hitchlogmp-dev.firebasestorage.app",
    )

    /** `"dev"` selects the dev project; anything else (including null) selects prod. */
    fun forEnvironment(environment: String?): FirebaseProjectConfig =
        if (environment == "dev") dev else prod
}
