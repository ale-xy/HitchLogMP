package org.gmautostop.hitchlogmp.data

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.Direction
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.Timestamp
import dev.gitlive.firebase.firestore.code
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.logic.isSameMinute
import org.gmautostop.hitchlogmp.domain.logic.storedInstantFor
import org.gmautostop.hitchlogmp.domain.logic.timeZoneOrDevice
import org.gmautostop.hitchlogmp.domain.model.ChangeType
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.toInstant
import org.gmautostop.hitchlogmp.toLocalDateTime
import org.gmautostop.hitchlogmp.toTimestamp
import kotlin.coroutines.cancellation.CancellationException
import org.lighthousegames.logging.logging
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private class NotAuthenticatedException : Exception("Not authenticated")
private class NotFoundException(id: String) : Exception("Document $id doesn't exist")

/**
 * A snapshot listener denied by the security rules. For a log's records/history this is usually
 * transient: rules check the log document (`ownsLog`), and right after the log is created (or when
 * queued offline writes are sent on reconnect) the listen can reach the server before the log.
 * Same check on every platform: GitLive maps Android/iOS/JS errors to [FirebaseFirestoreException].
 */
private fun Throwable.isPermissionDenied(): Boolean =
    this is FirebaseFirestoreException && code == FirestoreExceptionCode.PERMISSION_DENIED

@OptIn(ExperimentalUuidApi::class, ExperimentalCoroutinesApi::class)
internal class FirestoreRepository(
    private val authService: AuthService,
    private val syncTracker: FirestoreSyncTracker
) : Repository {
    private val firestore = Firebase.firestore

    private val logsRef = firestore.collection("logs")
    private fun logRecordsRef(logId: String) = firestore.collection("logs/$logId/records")
    private fun recordHistoryRef(logId: String, recordId: String) = 
        firestore.collection("logs/$logId/records/$recordId/history")

    init {
        firestore.setLoggingEnabled(true)
    }

    private fun <T> repositoryFlow(isWrite: Boolean = false, body: suspend () -> T): Flow<Response<T>> =
        flow {
            emit(Response.Loading())
            val result = body()
            if (isWrite) {
                syncTracker.trackWrite()
            }
            emit(Response.Success(result))
        }.catch { error ->
            val appError = when (error) {
                is NotAuthenticatedException -> AppError.NotAuthenticated
                is NotFoundException -> AppError.NotFound
                else -> AppError.NetworkError(error.message ?: "Unknown error")
            }
            log.e(err = error) { appError.displayMessage }
            emit(Response.Failure(appError))
        }.flowOn(Dispatchers.Default)

    private suspend inline fun <T> firestoreWrite(
        operationName: String,
        crossinline block: suspend () -> T
    ) {
        try {
            withTimeout(100) {
                block()
            }
        } catch (e: TimeoutCancellationException) {
            log.d { "$operationName: operation timed out, but write is queued locally" }
        }
    }

    /**
     * Wraps a Firestore snapshot query with authentication check.
     * Automatically cancels the listener when user logs out.
     * Re-subscribes on PERMISSION_DENIED with a bounded backoff ([retryWithBackoff], [BackoffPolicy]).
     *
     * @param onUnauthenticated Flow to emit when user is not authenticated
     * @param errorMessage Error message prefix for logging
     * @param snapshotQuery Lambda that creates the Firestore snapshot flow when authenticated
     */
    private fun <T> authenticatedSnapshot(
        errorMessage: String,
        onUnauthenticated: () -> Flow<T>,
        snapshotQuery: (userId: String) -> Flow<T>
    ): Flow<Response<T>> {
        return authService.currentUser
            .map { user -> user?.id }
            .flatMapLatest { userId ->
                if (userId == null) {
                    onUnauthenticated()
                } else {
                    // A listener terminated by PERMISSION_DENIED is not re-attached by Firestore:
                    // subscribe again with a backoff; after the retries the error goes on as before.
                    snapshotQuery(userId).retryWithBackoff(
                        onRetry = { cause, retry, delay ->
                            log.w { "$errorMessage: ${cause.message}; re-subscribing in $delay (retry $retry)" }
                        },
                        shouldRetry = { it.isPermissionDenied() },
                    )
                }
            }
            .map<T, Response<T>> { Response.Success(it) }
            .catch { error ->
                log.e(err = error) { "$errorMessage: ${error.message}" }
                val appError = when (error) {
                    is NotAuthenticatedException -> AppError.NotAuthenticated
                    is NotFoundException -> AppError.NotFound
                    else -> AppError.NetworkError(error.message ?: errorMessage)
                }
                emit(Response.Failure(appError))
            }
            .flowOn(Dispatchers.Default)
    }

    /**
     * Wraps a Firestore snapshot query with authentication check.
     * Returns empty value when user logs out.
     */
    private fun <T> authenticatedSnapshot(
        emptyValue: T,
        errorMessage: String,
        snapshotQuery: (userId: String) -> Flow<T>
    ): Flow<Response<T>> = authenticatedSnapshot(
        errorMessage = errorMessage,
        onUnauthenticated = { flow { emit(emptyValue) } },
        snapshotQuery = snapshotQuery
    )

    /**
     * Wraps a Firestore snapshot query with authentication check.
     * Throws NotAuthenticatedException when user logs out.
     */
    private fun <T> authenticatedSnapshot(
        errorMessage: String,
        snapshotQuery: (userId: String) -> Flow<T>
    ): Flow<Response<T>> = authenticatedSnapshot(
        errorMessage = errorMessage,
        onUnauthenticated = { flow { throw NotAuthenticatedException() } },
        snapshotQuery = snapshotQuery
    )

    /**
     * Checks if user is authenticated and returns userId.
     * Throws NotAuthenticatedException if not authenticated.
     */
    private fun requireAuth(): String {
        return authService.currentUser.value?.id
            ?: throw NotAuthenticatedException()
    }

    /**
     * The chronicle's time zone, following changes of the log document. Records store moments and
     * are shown as LocalDateTime in this zone, so a zone change re-emits the converted records.
     * A log without the field (created before it existed) or a missing log uses the device zone.
     */
    private fun logTimeZoneFlow(logId: String): Flow<TimeZone> =
        logsRef.document(logId).snapshots
            .map { snapshot -> if (snapshot.exists) snapshot.data<HitchLog>().timeZone else null }
            .distinctUntilChanged()
            .map { timeZoneOrDevice(it) }

    /** One-shot read of the chronicle's time zone: from the local cache first (works offline). */
    private suspend fun logTimeZone(logId: String): TimeZone {
        val document = logsRef.document(logId)
        val snapshot = try {
            document.get(Source.CACHE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.d { "logTimeZone: $logId is not in the cache, reading from the server" }
            document.get()
        }
        return timeZoneOrDevice(if (snapshot.exists) snapshot.data<HitchLog>().timeZone else null)
    }

    override fun getLogs() = authenticatedSnapshot(
        emptyValue = emptyList<HitchLog>(),
        errorMessage = "getLogs error"
    ) { userId ->
        logsRef
            .where { "userId" equalTo userId }
            .orderBy("creationTime", Direction.DESCENDING)
            .snapshots.map { snapshot ->
                snapshot.documents.map { document ->
                    document.data<HitchLog>()
                }
            }
    }


    override fun getLog(logId: String): Flow<Response<HitchLog>> = 
        authenticatedSnapshot(
            errorMessage = "getLog error"
        ) { userId ->
            logsRef.document(logId).snapshots
                .map { snapshot ->
                    if (!snapshot.exists) throw NotFoundException(logId)
                    snapshot.data<HitchLog>()
                }
        }

    override fun addLog(log: HitchLog) = repositoryFlow(isWrite = true) {
        val userId = requireAuth()
        val id = Uuid.random().toString()
        firestoreWrite("addLog") {
            logsRef.document(id).set(log.copy(id = id, userId = userId))
        }
        id
    }

    override fun updateLog(log: HitchLog) = repositoryFlow(isWrite = true) {
        requireAuth()
        firestoreWrite("updateLog") {
            logsRef.document(log.id).set(log)
        }
        log.id
    }

    override fun deleteLog(id: String) = repositoryFlow(isWrite = true) {
        requireAuth()
        firestoreWrite("deleteLog") {
            logsRef.document(id).delete()
        }
    }

    override fun getLogRecords(logId: String) = 
        authenticatedSnapshot(
            emptyValue = emptyList(),
            errorMessage = "getLogRecords error"
        ) { userId ->
            val stored = logRecordsRef(logId).orderBy("timestamp").snapshots().map { snapshot ->
                snapshot.documents.map { document -> document.data<FirestoreHitchLogRecord>() }
                    .filter { !it.deleted }
            }
            stored.combine(logTimeZoneFlow(logId)) { records, timeZone ->
                records.map { it.toHitchLogRecord(timeZone) }
            }
        }

    override fun getRecord(logId: String, recordId: String) = repositoryFlow {
        val stored = with(logRecordsRef(logId).document(recordId).get(Source.CACHE)) {
            when {
                !exists -> throw NotFoundException(recordId)
                else -> data<FirestoreHitchLogRecord>()
            }
        }
        stored.toHitchLogRecord(logTimeZone(logId))
    }

    override fun addRecord(logId: String, record: HitchLogRecord) = repositoryFlow(isWrite = true) {
        requireAuth()
        val id = Uuid.random().toString()
        val timeZone = logTimeZone(logId)

        val firestoreRecord = FirestoreHitchLogRecord(
            record,
            id,
            getNextTime(logId, record.time, timeZone)
        )

        firestoreWrite("addRecord") {
            logRecordsRef(logId).document(id).set(firestoreRecord)
        }

        writeHistory(logId, id, ChangeType.CREATE, firestoreRecord)
        updateDateCache(logId)
    }

    override fun updateRecord(logId: String, record: HitchLogRecord) = repositoryFlow(isWrite = true) {
        requireAuth()
        val existing = logRecordsRef(logId).document(record.id).get(Source.CACHE).data<FirestoreHitchLogRecord>()
        val timeZone = logTimeZone(logId)

        // The edit form only carries HH:mm, so compare at minute precision and keep the
        // stored timestamp (including its ordering seconds) if the minute didn't change.
        val updatedRecord = if (isSameMinute(existing.timestamp.toLocalDateTime(timeZone), record.time)) {
            FirestoreHitchLogRecord(
                from = record.copy(edited = true),
                timestamp = existing.timestamp
            )
        } else {
            FirestoreHitchLogRecord(
                from = record.copy(edited = true),
                timestamp = getNextTime(logId, record.time, timeZone, excludeId = record.id)
            )
        }

        // Write history AFTER computing new state — stores AFTER state
        writeHistory(logId, record.id, ChangeType.UPDATE, updatedRecord)

        firestoreWrite("updateRecord") {
            logRecordsRef(logId).document(updatedRecord.id).set(updatedRecord)
        }
        updateDateCache(logId)
    }

    override fun deleteRecord(logId: String, record: HitchLogRecord) = repositoryFlow(isWrite = true) {
        requireAuth()
        
        // Write history entry before soft delete
        writeHistory(logId, record.id, ChangeType.DELETE, FirestoreHitchLogRecord(record, logTimeZone(logId)))
        
        firestoreWrite("deleteRecord") {
            logRecordsRef(logId).document(record.id).update(
                "deleted" to true,
                "edited" to true
            )
        }
        updateDateCache(logId)
    }

    override fun saveRecord(logId: String, record: HitchLogRecord) =
        when {
            record.id.isEmpty() -> addRecord(logId, record)
            else -> updateRecord(logId, record)
        }

    override fun getRecordHistory(logId: String, recordId: String) =
        authenticatedSnapshot(
            emptyValue = emptyList(),
            errorMessage = "getRecordHistory error"
        ) { userId ->
            recordHistoryRef(logId, recordId)
                .orderBy("editedAt", Direction.ASCENDING)
                .snapshots
                .map { snapshot ->
                    snapshot.documents.map { document -> document.data<FirestoreHitchLogRecordHistoryEntry>() }
                }
                .combine(logTimeZoneFlow(logId)) { entries, timeZone ->
                    entries.map { it.toHitchLogRecordHistoryEntry(timeZone) }
                }
        }

    override fun getLogHistory(logId: String) =
        authenticatedSnapshot(
            emptyValue = emptyList(),
            errorMessage = "getLogHistory error"
        ) { userId ->
            logRecordsRef(logId).snapshots.map { recordsSnapshot ->
                val allHistory = mutableListOf<Pair<String, FirestoreHitchLogRecordHistoryEntry>>()
                
                recordsSnapshot.documents.forEach { recordDoc ->
                    val recordId = recordDoc.id
                    // For each record, get its history subcollection
                    val historyDocs = recordHistoryRef(logId, recordId)
                        .get()
                        .documents
                    
                    historyDocs.forEach { historyDoc ->
                        allHistory.add(recordId to historyDoc.data<FirestoreHitchLogRecordHistoryEntry>())
                    }
                }
                
                // Sort by editedAt descending
                allHistory.sortedByDescending { it.second.editedAt.toInstant() }
            }.combine(logTimeZoneFlow(logId)) { entries, timeZone ->
                entries.map { (recordId, entry) -> recordId to entry.toHitchLogRecordHistoryEntry(timeZone) }
            }
        }

    private suspend fun writeHistory(
        logId: String,
        recordId: String,
        changeType: ChangeType,
        snapshot: FirestoreHitchLogRecord
    ) {
        // The record's moment is copied as is — no time zone conversion on the write path.
        val firestoreEntry = FirestoreHitchLogRecordHistoryEntry(
            historyId = Uuid.random().toString(),
            editedAt = Clock.System.now().toTimestamp(),
            changeType = changeType.name,
            timestamp = snapshot.timestamp,
            type = snapshot.type,
            text = snapshot.text
        )

        firestoreWrite("writeHistory") {
            recordHistoryRef(logId, recordId)
                .document(firestoreEntry.historyId)
                .set(firestoreEntry)
        }
    }

    private suspend fun updateDateCache(logId: String) {
        try {
            val records = logRecordsRef(logId).get().documents
                .map { it.data<FirestoreHitchLogRecord>() }
                .filter { !it.deleted }

            val timestamps = records.map { it.timestamp }
            val startDate = timestamps.minByOrNull { it.seconds }
            val endDate = timestamps.maxByOrNull { it.seconds }

            firestoreWrite("updateDateCache") {
                logsRef.document(logId).update(
                    "startDate" to startDate,
                    "endDate" to endDate
                )
            }
        } catch (e: Exception) {
            log.e(err = e) { "updateDateCache failed for $logId" }
        }
    }

    /** [enteredTime] is wall-clock time in the chronicle's [timeZone]; see [storedInstantFor]. */
    private suspend fun getNextTime(
        logId: String,
        enteredTime: LocalDateTime,
        timeZone: TimeZone,
        excludeId: String? = null
    ): Timestamp {
        val enteredTimestamp = enteredTime.toTimestamp(timeZone)
        val existingInMinute = logRecordsRef(logId)
                    .where { "timestamp" greaterThanOrEqualTo enteredTimestamp }
                    .where { "timestamp" lessThan enteredTimestamp.addMinute() }
                    .get(Source.CACHE)
                    .documents.map { it.data<FirestoreHitchLogRecord>() }
                    .filter { it.id != excludeId }
                    .map { it.timestamp.toInstant() }
        return storedInstantFor(enteredTime, existingInMinute, timeZone).toTimestamp()
    }

    private fun Timestamp.addMinute(): Timestamp = Timestamp(seconds + 60, nanoseconds)

    companion object {
        val log = logging()
    }
}
