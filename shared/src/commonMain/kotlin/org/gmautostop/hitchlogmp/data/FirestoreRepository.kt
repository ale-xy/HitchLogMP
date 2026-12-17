package org.gmautostop.hitchlogmp.data

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.Direction
import dev.gitlive.firebase.firestore.DocumentReference
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.ServerTimestampBehavior
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.Timestamp
import dev.gitlive.firebase.firestore.WriteBatch
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import org.gmautostop.hitchlogmp.domain.logic.isSameMinute
import org.gmautostop.hitchlogmp.domain.logic.storedInstantFor
import org.gmautostop.hitchlogmp.domain.logic.timeZoneOrDevice
import org.gmautostop.hitchlogmp.domain.model.ChangeType
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.RecordSync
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

@OptIn(ExperimentalUuidApi::class)
internal class FirestoreRepository(
    private val flows: FirestoreFlows,
    private val firestore: FirebaseFirestore = Firebase.firestore,
) : Repository {
    private val logsRef = firestore.collection("logs")
    private fun logRecordsRef(logId: String) = firestore.collection("logs/$logId/records")
    private fun recordHistoryRef(logId: String, recordId: String) = 
        firestore.collection("logs/$logId/records/$recordId/history")

    init {
        firestore.setLoggingEnabled(true)
    }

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
     * The chronicle's time zone, following changes of the log document. Records store moments and
     * are shown as LocalDateTime in this zone, so a zone change re-emits the converted records.
     * A log without the field (created before it existed) or a missing log uses the device zone.
     */
    private fun logTimeZoneFlow(logId: String): Flow<TimeZone> =
        logsRef.document(logId).snapshots
            .map { snapshot -> if (snapshot.exists) snapshot.data<HitchLog>().timeZone else null }
            .distinctUntilChanged()
            .map { timeZoneOrDevice(it) }

    /** One-shot read of the chronicle, from the local cache first (works offline). */
    private suspend fun cachedLog(logId: String): HitchLog? {
        val document = logsRef.document(logId)
        val snapshot = try {
            document.get(Source.CACHE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.d { "cachedLog: $logId is not in the cache, reading from the server" }
            document.get()
        }
        return if (snapshot.exists) snapshot.data<HitchLog>() else null
    }

    private suspend fun logTimeZone(logId: String): TimeZone =
        timeZoneOrDevice(cachedLog(logId)?.timeZone)

    override fun getLogs() = flows.authenticatedSnapshot(
        emptyValue = emptyList<HitchLog>(),
        errorMessage = "getLogs error"
    ) { userId ->
        logsRef
            .where { "userId" equalTo userId }
            .orderBy("creationTime", Direction.DESCENDING)
            .snapshots.map { snapshot ->
                snapshot.documents.map { document ->
                    document.data<HitchLog>(ServerTimestampBehavior.PREVIOUS)
                }
            }
    }


    override fun getLog(logId: String): Flow<Response<HitchLog>> =
        flows.authenticatedSnapshot(
            errorMessage = "getLog error",
            retryAfterSnapshot = false,
        ) {
            logsRef.document(logId).snapshots
                .map { snapshot ->
                    if (!snapshot.exists) throw NotFoundException(logId)
                    snapshot.data<HitchLog>(ServerTimestampBehavior.PREVIOUS)
                }
        }

    override fun addLog(log: HitchLog) = flows.repositoryFlow(isWrite = true) {
        val userId = flows.requireAuth()
        val id = Uuid.random().toString()
        firestoreWrite("addLog") {
            logsRef.document(id).set(log.copy(id = id, userId = userId, lastRecordSync = null))
        }
        id
    }

    override fun updateLog(log: HitchLog) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        firestoreWrite("updateLog") {
            logsRef.document(log.id).set(log, "name", "teamId", "team", "comment", "color", "timeZone")
        }
        log.id
    }

    override fun deleteLog(id: String) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        firestoreWrite("deleteLog") {
            val logRef = logsRef.document(id)
            val cached = logRef.get(Source.CACHE).let { snapshot ->
                if (snapshot.exists) snapshot.data<HitchLog>() else null
            }
            val reservationId = cached?.chronicleReservationId
            val participantId = cached?.participantId
            if (cached?.raceId?.isNotBlank() == true && reservationId != null && participantId != null) {
                firestore.batch()
                    .delete(logRef)
                    .delete(firestore.document("races/${cached.raceId}/participants/$participantId/raceChronicle/reservation"))
                    .commit()
            } else {
                logRef.delete()
            }
        }
    }

    override fun getLogRecords(logId: String) = 
        flows.authenticatedSnapshot(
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

    override fun getRecord(logId: String, recordId: String) = flows.repositoryFlow {
        val stored = with(logRecordsRef(logId).document(recordId).get(Source.CACHE)) {
            when {
                !exists -> throw NotFoundException(recordId)
                else -> data<FirestoreHitchLogRecord>()
            }
        }
        stored.toHitchLogRecord(logTimeZone(logId))
    }

    // Invited editors, like crew members, need attribution and server acknowledgement.
    private fun HitchLog?.recordAuthor(uid: String): String? =
        uid.takeIf { this != null && (isRaceLog || userId != uid) }

    override fun addRecord(logId: String, record: HitchLogRecord) = flows.repositoryFlow(isWrite = true) {
        val userId = flows.requireAuth()
        val id = Uuid.random().toString()
        val log = cachedLog(logId)
        val timeZone = timeZoneOrDevice(log?.timeZone)
        val authorUid = log.recordAuthor(userId)

        val firestoreRecord = FirestoreHitchLogRecord(
            record,
            id,
            getNextTime(logId, record.time, timeZone)
        ).copy(
            authorUid = authorUid,
            serverCreatedAt = authorUid?.let { Timestamp.ServerTimestamp },
        )

        writeRecordChange(logId, firestoreRecord, ChangeType.CREATE, authorUid) { ref, historyId ->
            set(ref, firestoreRecord.copy(lastHistoryId = historyId))
        }
    }

    override fun updateRecord(logId: String, record: HitchLogRecord) = flows.repositoryFlow(isWrite = true) {
        val userId = flows.requireAuth()
        val existing = logRecordsRef(logId).document(record.id).get(Source.CACHE).data<FirestoreHitchLogRecord>()
        val log = cachedLog(logId)
        val timeZone = timeZoneOrDevice(log?.timeZone)
        val authorUid = log.recordAuthor(userId)

        // The edit form only carries HH:mm, so compare at minute precision and keep the
        // stored timestamp (including its ordering seconds) if the minute didn't change.
        val timestamp = if (isSameMinute(existing.timestamp.toLocalDateTime(timeZone), record.time)) {
            existing.timestamp
        } else {
            getNextTime(logId, record.time, timeZone, excludeId = record.id)
        }
        val updatedRecord = FirestoreHitchLogRecord(record.copy(edited = true), timestamp = timestamp)

        writeRecordChange(logId, updatedRecord, ChangeType.UPDATE, authorUid) { ref, historyId ->
            // A locally created record can still be waiting for its server timestamp.
            set(ref, updatedRecord.copy(lastHistoryId = historyId), *editableRecordFields)
        }
    }

    override fun deleteRecord(logId: String, record: HitchLogRecord) = flows.repositoryFlow(isWrite = true) {
        val userId = flows.requireAuth()
        val authorUid = cachedLog(logId).recordAuthor(userId)
        val existing = logRecordsRef(logId).document(record.id).get(Source.CACHE).data<FirestoreHitchLogRecord>()

        writeRecordChange(logId, existing.copy(id = record.id), ChangeType.DELETE, authorUid) { ref, historyId ->
            update(ref, "deleted" to true, "edited" to true, "lastHistoryId" to historyId)
        }
    }

    override fun saveRecord(logId: String, record: HitchLogRecord) =
        when {
            record.id.isEmpty() -> addRecord(logId, record)
            else -> updateRecord(logId, record)
        }

    override fun getRecordHistory(logId: String, recordId: String) =
        flows.authenticatedSnapshot(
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
        flows.authenticatedSnapshot(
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

    private suspend fun writeRecordChange(
        logId: String,
        snapshot: FirestoreHitchLogRecord,
        changeType: ChangeType,
        authorUid: String?,
        writeRecord: WriteBatch.(DocumentReference, String) -> WriteBatch,
    ) {
        // The record's moment is copied as is — no time zone conversion on the write path.
        val firestoreEntry = FirestoreHitchLogRecordHistoryEntry(
            historyId = Uuid.random().toString(),
            editedAt = Clock.System.now().toTimestamp(),
            changeType = changeType.name,
            timestamp = snapshot.timestamp,
            type = snapshot.type,
            text = snapshot.text,
            checkpointId = snapshot.checkpointId,
            meetParticipantId = snapshot.meetParticipantId,
            meetRawNumber = snapshot.meetRawNumber,
            checkpointCode = snapshot.checkpointCode,
            checkpointDescription = snapshot.checkpointDescription,
            finishCondition = snapshot.finishCondition,
            meetNumber = snapshot.meetNumber,
            meetNames = snapshot.meetNames,
            marks = snapshot.marks,
            authorUid = authorUid,
        )

        val recordRef = logRecordsRef(logId).document(snapshot.id)
        val historyRef = recordHistoryRef(logId, snapshot.id).document(firestoreEntry.historyId)
        val marker = RecordSync(Timestamp.ServerTimestamp, recordRef.id, firestoreEntry.historyId)
        val batch = firestore.batch()
            .writeRecord(recordRef, firestoreEntry.historyId)
            .set(historyRef, firestoreEntry)
            .updateFields(logsRef.document(logId)) { "lastRecordSync" to marker }
        if (authorUid == null) {
            firestoreWrite("writeRecordChange: $changeType") { batch.commit() }
        } else {
            // An offline batch can stay queued when the editor closes. Only the batch's
            // own acknowledgement reports success while the editor is still open.
            coroutineScope {
                val commit = async(start = CoroutineStart.UNDISPATCHED) { batch.commit() }
                flows.trackPendingWrite()
                commit.await()
            }
        }
        updateDateCache(logId)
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
        } catch (e: CancellationException) {
            throw e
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
        private val editableRecordFields = arrayOf(
            "id", "timestamp", "type", "text", "deleted", "edited",
            "checkpointId", "meetParticipantId", "meetRawNumber", "marks", "lastHistoryId",
            "checkpointCode", "checkpointDescription", "finishCondition", "meetNumber", "meetNames",
        )
    }
}
