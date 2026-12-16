package org.gmautostop.hitchlogmp.data.race

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.FirebaseApp
import dev.gitlive.firebase.FirebaseOptions
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.WriteBatch
import dev.gitlive.firebase.firestore.externals.connectFirestoreEmulator
import dev.gitlive.firebase.firestore.firestore
import dev.gitlive.firebase.firestore.js
import dev.gitlive.firebase.initialize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.promise
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import org.gmautostop.hitchlogmp.data.AuthService
import org.gmautostop.hitchlogmp.data.FirestoreFlows
import org.gmautostop.hitchlogmp.data.FirestoreRepository
import org.gmautostop.hitchlogmp.data.FirestoreSyncTracker
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.js.Promise
import kotlin.js.json
import kotlin.random.Random
import kotlin.test.fail

// Test harness for the emulator tests (*EmulatorTest, run by shared/emulator-tests/run.sh).
// Every signed-in user is a separate Firebase app (own Auth + Firestore instance) signed in to the Auth
// emulator with email/password, so the rules see a real request.auth (sign_in_provider "password").
// The admin app uses the emulator's "owner" token: it bypasses the rules — for seeding and checks only.

/** Ports: firebase.emulator-tests.json (repository root). A demo-* project never reaches real Firebase. */
internal object RaceEmulator {
    const val PROJECT_ID = "demo-hitchlogmp"
    const val HOST = "127.0.0.1"
    const val FIRESTORE_PORT = 8180
    const val AUTH_PORT = 9199
    const val TEST_TIMEOUT_MS = 110_000L
}

/** `roles/{uid}` — written only with the rules bypassed (Admin SDK / Console in real projects). */
@Serializable
internal data class TestRole(val organizer: Boolean = false)

/**
 * A signed-in user with their own [FirestoreRaceRepository]. [code] — their invite code
 * (`userCodes/{code}`), null for a user without one.
 */
internal class TestUser(
    val name: String,
    val uid: String,
    val code: String?,
    val firestore: FirebaseFirestore,
    val races: FirestoreRaceRepository,
    flows: FirestoreFlows,
) {
    val records by lazy { FirestoreRepository(flows, firestore) }
}

/**
 * One test's world: fresh apps and users with unique names, deleted in [close]. Data of different
 * tests never meets: every test creates its own users and races (ids are random).
 */
internal class RaceWorld private constructor(
    private val adminApp: FirebaseApp,
    /** Bypasses the rules: seeding and checking what is stored. */
    val admin: FirebaseFirestore,
) {
    private val apps = mutableListOf(adminApp)
    private val scopes = mutableListOf<CoroutineScope>()
    private val suffix = randomSuffix()

    /**
     * Creates and signs in a user (email/password: an account, not anonymous). [organizer] —
     * `roles/{uid}.organizer`, may create races. [withCode] — an invite code in `userCodes`.
     */
    suspend fun user(name: String, organizer: Boolean = false, withCode: Boolean = true): TestUser {
        val app = newApp("$name-$suffix")
        val auth = Firebase.auth(app)
        auth.useEmulator(RaceEmulator.HOST, RaceEmulator.AUTH_PORT)
        val firestore = connectedFirestore(app, mockUserToken = null)
        val scope = CoroutineScope(SupervisorJob()).also { scopes += it }
        val authService = AuthService(auth, scope)
        val uid = auth.createUserWithEmailAndPassword("$name-$suffix@example.com", "password-$suffix").user!!.uid
        authService.currentUser.first { it?.id == uid }

        if (organizer) admin.collection("roles").document(uid).set(TestRole(organizer = true))
        val code = if (withCode) InviteCode.generate().also { code ->
            admin.collection("userCodes").document(code).set(FirestoreUserCode(uid = uid, displayName = name))
        } else null

        val flows = FirestoreFlows(authService, FirestoreSyncTracker())
        return TestUser(name, uid, code, firestore, FirestoreRaceRepository(flows, firestore), flows)
    }

    /** Runs [writes] with the rules bypassed, in batches of [chunk]. */
    suspend fun seed(writes: List<(WriteBatch) -> WriteBatch>, chunk: Int = 400) {
        writes.chunked(chunk).forEach { part -> part.fold(admin.batch()) { batch, write -> write(batch) }.commit() }
    }

    suspend fun exists(path: String): Boolean = admin.document(path).get().exists

    suspend fun count(collectionPath: String): Int = admin.collection(collectionPath).get().documents.size

    suspend fun close() {
        scopes.forEach { it.cancel() }
        apps.forEach { runCatching { it.delete() } }
    }

    private fun newApp(name: String): FirebaseApp =
        Firebase.initialize(
            context = null,
            options = FirebaseOptions(
                applicationId = "1:000000000000:web:0000000000000000",
                apiKey = "fake-api-key",
                projectId = RaceEmulator.PROJECT_ID,
            ),
            name = name,
        ).also { apps += it }

    companion object {
        suspend fun create(): RaceWorld {
            val suffix = randomSuffix()
            val adminApp = Firebase.initialize(
                context = null,
                options = FirebaseOptions(
                    applicationId = "1:000000000000:web:0000000000000000",
                    apiKey = "fake-api-key",
                    projectId = RaceEmulator.PROJECT_ID,
                ),
                name = "admin-$suffix",
            )
            return RaceWorld(adminApp, connectedFirestore(adminApp, mockUserToken = "owner"))
        }

        /**
         * The app's Firestore connected to the emulator. GitLive's useEmulator connects only when
         * settings are set, so the JS SDK's connectFirestoreEmulator is called directly, before any use.
         */
        private fun connectedFirestore(app: FirebaseApp, mockUserToken: String?): FirebaseFirestore {
            val firestore = Firebase.firestore(app)
            val options = if (mockUserToken != null) json("mockUserToken" to mockUserToken) else undefined
            connectFirestoreEmulator(firestore.js, RaceEmulator.HOST, RaceEmulator.FIRESTORE_PORT, options)
            return firestore
        }

        private fun randomSuffix(): String = Random.nextLong(0, Long.MAX_VALUE).toString(36)
    }
}

/** A test body with a fresh [RaceWorld]; returns the Promise Mocha waits for (real time, not runTest's). */
@OptIn(DelicateCoroutinesApi::class)
internal fun raceEmulatorTest(
    timeoutMs: Long = RaceEmulator.TEST_TIMEOUT_MS,
    body: suspend RaceWorld.() -> Unit,
): Promise<Unit> = GlobalScope.promise {
    val world = RaceWorld.create()
    try {
        withTimeout(timeoutMs) { world.body() }
    } finally {
        world.close()
    }
}

/** The first result after Loading. */
internal suspend fun <T> Flow<Response<T>>.result(): Response<T> = first { it !is Response.Loading }

internal suspend fun <T> Flow<Response<T>>.success(): T = when (val r = result()) {
    is Response.Success -> r.data
    is Response.Failure -> fail("Expected success, got ${r.error}")
    is Response.Loading -> error("unreachable")
}

internal suspend fun <T> Flow<Response<T>>.failure(): AppError = when (val r = result()) {
    is Response.Failure -> r.error
    is Response.Success -> fail("Expected a failure, got success: ${r.data}")
    is Response.Loading -> error("unreachable")
}

/** Rejected by the rules: GitLive maps the JS error to FirebaseFirestoreException, the repository to NetworkError. */
internal fun AppError.isPermissionDenied(): Boolean =
    this is AppError.NetworkError && message.contains("permission", ignoreCase = true)
