package org.gmautostop.hitchlogmp.data.race

import dev.gitlive.firebase.firestore.ServerTimestampBehavior
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.Timestamp
import dev.gitlive.firebase.firestore.js
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.await
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.gmautostop.hitchlogmp.data.FirestoreHitchLogRecord
import org.gmautostop.hitchlogmp.data.FirestoreHitchLogRecordHistoryEntry
import org.gmautostop.hitchlogmp.domain.model.ChangeType
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.CheckpointMark
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.loadTimeZoneDatabase
import kotlin.time.Clock
import org.gmautostop.hitchlogmp.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RaceRecordEmulatorTest {
    init {
        loadTimeZoneDatabase()
    }

    private val record = HitchLogRecord(
        time = LocalDateTime(2026, 12, 15, 9, 0),
        type = HitchLogRecordType.CHECKPOINT,
        text = "КП 1",
        checkpointId = "checkpoint-1",
        marks = listOf(CheckpointMark(rawNumber = "7", time = LocalTime(9, 0))),
    )

    @Test
    fun parallelOfflineWritesAndEditsKeepTheTwoAuthors() = raceEmulatorTest {
        val crew = linkedCrew()
        // The organizer is only needed for setup. Its idle Firestore streams compete
        // with both offline clients for Chrome's connections to the same emulator.
        crew.organizer.firestore.disableNetwork()
        val logId = crew.leader.races.createRaceLog(storedRace(crew.raceId), crew.participant).success()
        val logPath = "logs/$logId"
        val recordsPath = "$logPath/records"
        val writers = listOf(crew.leader, crew.partner)
        admin.disableNetwork()
        withOpenChronicles(writers, logId) {
            for (writer in writers) writer.firestore.disableNetwork()
            admin.enableNetwork()

            // A queued write is visible locally before the server can acknowledge it.
            val creates = writers.mapIndexed { index, writer ->
                async { writer.records.addRecord(logId, record.copy(text = "КП ${index + 1}")).success() }
            }
            for ((writer, comment) in writers.zip(listOf("КП 1", "КП 2"))) {
                val local = writer.firestore.collection(recordsPath).snapshots
                    .first { it.documents.size == 1 }.documents.single()
                val localRecord = writer.records.getRecord(logId, local.id).success()
                assertEquals(writer.uid, localRecord.authorUid)
                assertEquals(comment, localRecord.text)
                assertEquals(record.checkpointId, localRecord.checkpointId)
                assertEquals(record.marks, localRecord.marks)
                assertNull(localRecord.serverCreatedAt)
                assertNull(writer.firestore.document(logPath).get(Source.CACHE)
                    .data<HitchLog>(ServerTimestampBehavior.PREVIOUS).lastRecordSync?.acceptedAt)
                assertEquals(1, writer.firestore.collection("$recordsPath/${local.id}/history").get(Source.CACHE).documents.size)
            }
            assertEquals(0, count(recordsPath))
            creates.forEach { assertFalse(it.isCompleted) }
            assertNull(admin.document(logPath).get(Source.SERVER).data<HitchLog>().lastRecordSync)

            for ((index, writer) in writers.withIndex()) {
                writer.firestore.enableNetwork()
                creates[index].await()
                waitForPendingWrites(writer.firestore.js).await()
                val accepted = assertNotNull(admin.document(logPath).get(Source.SERVER).data<HitchLog>().lastRecordSync)
                val acceptedRecord = admin.document("$recordsPath/${accepted.recordId}").get().data<FirestoreHitchLogRecord>()
                assertEquals(writer.uid, acceptedRecord.authorUid)
                assertEquals(acceptedRecord.serverCreatedAt, accepted.acceptedAt)
            }
            val created = assertNotNull(admin.document(logPath).get(Source.SERVER).data<HitchLog>().lastRecordSync)
            val stored = admin.collection(recordsPath).get().documents.map { it.data<FirestoreHitchLogRecord>() }
            assertEquals(writers.map { it.uid }.toSet(), stored.map { it.authorUid }.toSet())
            assertTrue(stored.all { it.serverCreatedAt != null })
            assertEquals("КП 1", stored.single { it.authorUid == crew.leader.uid }.text)
            assertEquals("КП 2", stored.single { it.authorUid == crew.partner.uid }.text)
            for (saved in stored) {
                assertEquals(record.checkpointId, saved.checkpointId)
                assertEquals(record.marks, saved.marks)
            }

            val recordId = stored.single { it.authorUid == crew.leader.uid }.id
            val recordPath = "$recordsPath/$recordId"
            val changes = listOf("Правка ведущего", "Правка ведомого")
            for (writer in writers) {
                assertEquals(2, writer.firestore.collection(recordsPath).get(Source.SERVER).documents.size)
                // A collection read does not guarantee that the parent log listener has caught up.
                assertEquals(created, writer.firestore.document(logPath).get(Source.SERVER).data<HitchLog>().lastRecordSync)
                writer.firestore.disableNetwork()
            }
            val edits = writers.mapIndexed { index, writer ->
                val original = writer.records.getRecord(logId, recordId).success()
                async { writer.records.updateRecord(logId, original.copy(text = changes[index])).success() }
            }
            writers.forEachIndexed { index, writer ->
                writer.firestore.document(recordPath).snapshots.first {
                    it.exists && it.data<FirestoreHitchLogRecord>().text == changes[index]
                }
                val local = writer.firestore.document(logPath).get(Source.CACHE)
                    .data<HitchLog>(ServerTimestampBehavior.PREVIOUS)
                assertEquals(created.acceptedAt, local.lastRecordSync?.acceptedAt)
            }
            assertEquals(created, admin.document(logPath).get(Source.SERVER).data<HitchLog>().lastRecordSync)
            edits.forEach { assertFalse(it.isCompleted) }
            admin.disableNetwork()
            for (writer in writers) writer.firestore.enableNetwork()
            edits.forEach { it.await() }
            admin.enableNetwork()

            val updated = admin.document(recordPath).get().data<FirestoreHitchLogRecord>()
            assertEquals(crew.leader.uid, updated.authorUid)
            assertTrue(updated.text in changes)
            assertNotNull(updated.serverCreatedAt)
            val versions = admin.collection("$recordPath/history").get().documents
                .map { it.data<FirestoreHitchLogRecordHistoryEntry>() }
            assertEquals(3, versions.size)
            assertEquals(changes.toSet(), versions.filter { it.changeType == ChangeType.UPDATE.name }.map { it.text }.toSet())
            assertEquals(writers.map { it.uid }.toSet(), versions.map { it.authorUid }.toSet())
            val edited = assertNotNull(admin.document(logPath).get(Source.SERVER).data<HitchLog>().lastRecordSync)
            assertEquals(recordId, edited.recordId)
            assertEquals(versions.single { it.text == updated.text }.historyId, edited.historyId)
            assertTrue((edited.acceptedAt as Timestamp).toInstant() >= (created.acceptedAt as Timestamp).toInstant())

            val toDelete = crew.partner.records.getRecord(logId, recordId).success()
            crew.partner.records.deleteRecord(logId, toDelete).success()
            waitForPendingWrites(crew.partner.firestore.js).await()
            val deleted = admin.document(recordPath).get().data<FirestoreHitchLogRecord>()
            assertTrue(deleted.deleted)
            val deleteVersion = admin.collection("$recordPath/history").get().documents
                .map { it.data<FirestoreHitchLogRecordHistoryEntry>() }
                .single { it.changeType == ChangeType.DELETE.name }
            assertEquals(crew.partner.uid, deleteVersion.authorUid)
            val accepted = assertNotNull(admin.document(logPath).get(Source.SERVER).data<HitchLog>().lastRecordSync)
            assertEquals(deleteVersion.historyId, accepted.historyId)
            assertTrue((accepted.acceptedAt as Timestamp).toInstant() >= (edited.acceptedAt as Timestamp).toInstant())
            assertEquals(accepted, admin.document(logPath).get(Source.SERVER).data<HitchLog>().lastRecordSync)
        }
    }

    @Test
    fun publicationRejectsQueuedEditAndLeavesHistoryUnchanged() = raceEmulatorTest {
        val crew = linkedCrew()
        crew.organizer.firestore.disableNetwork()
        val logId = crew.leader.races.createRaceLog(storedRace(crew.raceId), crew.participant).success()
        crew.leader.records.addRecord(logId, record).success()
        waitForPendingWrites(crew.leader.firestore.js).await()
        crew.leader.firestore.disableNetwork()
        val path = "logs/$logId/records"
        val accepted = assertNotNull(admin.document("logs/$logId").get(Source.SERVER).data<HitchLog>().lastRecordSync)
        val online = admin.collection(path).get(Source.SERVER).documents.single().data<FirestoreHitchLogRecord>()
        assertEquals(record.text, online.text)
        assertEquals(record.checkpointId, online.checkpointId)
        assertEquals(record.marks, online.marks)
        coroutineScope writes@{
            val (recordId, edit) = withOpenChronicles(listOf(crew.partner), logId) {
                val stored = crew.partner.firestore.collection(path).get(Source.CACHE).documents.single()
                crew.partner.firestore.disableNetwork()
                val cached = crew.partner.records.getRecord(logId, stored.id).success()
                val changed = cached.copy(text = "Офлайн-правка до публикации")
                val pending = this@writes.async { crew.partner.records.updateRecord(logId, changed).failure() }
                crew.partner.firestore.document("$path/${stored.id}").snapshots.first {
                    it.exists && it.data<FirestoreHitchLogRecord>().text == changed.text
                }
                assertFalse(pending.isCompleted)
                stored.id to pending
            }

            // Apply the publication marker while the writer is still offline.
            admin.document("races/${crew.raceId}").updateFields {
                "chroniclesPublishedAt" to Clock.System.now().toFirestoreTimestamp()
            }
            crew.partner.firestore.enableNetwork()
            assertTrue(edit.await().isPermissionDenied())

            val recordPath = "$path/$recordId"
            assertEquals(record.text, admin.document(recordPath).get().data<FirestoreHitchLogRecord>().text)
            assertEquals(1, count("$recordPath/history"))
            assertEquals(accepted, admin.document("logs/$logId").get(Source.SERVER).data<HitchLog>().lastRecordSync)
        }
    }

    /** Web Firestore keeps documents in its memory cache while their screen subscriptions are active. */
    private suspend fun <T> withOpenChronicles(
        users: List<TestUser>,
        logId: String,
        body: suspend CoroutineScope.() -> T,
    ): T = coroutineScope {
        val ready = users.flatMap { user ->
            val logLoaded = CompletableDeferred<Unit>()
            val recordsLoaded = CompletableDeferred<Unit>()
            val logSubscription = launch {
                user.firestore.document("logs/$logId").snapshots(includeMetadataChanges = true).collect { snapshot ->
                    if (snapshot.exists && !snapshot.metadata.isFromCache) logLoaded.complete(Unit)
                }
            }
            val recordsSubscription = launch {
                user.firestore.collection("logs/$logId/records").snapshots(includeMetadataChanges = true).collect { snapshot ->
                    if (!snapshot.metadata.isFromCache) recordsLoaded.complete(Unit)
                }
            }
            listOf(logLoaded to logSubscription, recordsLoaded to recordsSubscription)
        }
        try {
            ready.forEach { (loaded, _) -> loaded.await() }
            body()
        } finally {
            ready.forEach { (_, subscription) -> subscription.cancel() }
        }
    }
}
