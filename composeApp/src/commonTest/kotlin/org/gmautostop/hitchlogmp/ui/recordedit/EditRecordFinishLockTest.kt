package org.gmautostop.hitchlogmp.ui.recordedit

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.CheckpointMark
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.model.race.FinishMode
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.lighthousegames.logging.KmLogging
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class EditRecordFinishLockTest {
    @Test
    fun editorOpenedBeforeTeammateFinishesBlocksSaveAndDelete() = verifyEditor(raceId = "race") { vm, repository ->
        // The finish may still be in the local Firestore write queue.
        repository.records.value = Response.Success(listOf(lift, finish))

        vm.updateText("New note")
        vm.save()
        runCurrent()
        assertEquals(AppError.RaceChronicleFinished, vm.uiState.value.error)
        assertEquals(emptyList(), repository.saved)

        vm.delete()
        runCurrent()
        assertEquals(AppError.RaceChronicleFinished, vm.uiState.value.error)
        assertEquals(emptyList(), repository.deleted)
    }

    @Test
    fun publicationDisablesAnAlreadyOpenFinishEditor() = verifyEditor(
        raceId = "race",
        existing = finish,
        checkpoints = listOf(Checkpoint(id = "finish-checkpoint", code = FINISH_CODE)),
    ) { vm, repository ->
        repository.records.value = Response.Success(listOf(finish))
        runCurrent()
        assertTrue(vm.uiState.value.canSave)

        repository.race.value = Response.Success(Race(id = "race", chroniclesPublishedAt = publishedAt))
        runCurrent()
        assertTrue(vm.uiState.value.chroniclesPublished)
        assertFalse(vm.uiState.value.canEditFields)
        assertFalse(vm.uiState.value.canSave)
        vm.save()
        runCurrent()
        assertEquals(AppError.RaceChroniclePublished, vm.uiState.value.error)
        assertEquals(emptyList(), repository.saved)
    }

    @Test
    fun publicationBlocksRetireDeletion() = verifyEditor(
        raceId = "race",
        existing = lift.copy(type = HitchLogRecordType.RETIRE),
    ) { vm, repository ->
        assertTrue(vm.uiState.value.canDelete)
        repository.race.value = Response.Success(Race(id = "race", chroniclesPublishedAt = publishedAt))
        vm.delete()
        runCurrent()
        assertEquals(AppError.RaceChroniclePublished, vm.uiState.value.error)
        assertEquals(emptyList(), repository.deleted)
    }

    @Test
    fun editorBeforeFinishStillSaves() = verifyEditor(raceId = "race") { vm, repository ->
        vm.updateText("New note")
        vm.save()
        runCurrent()
        assertEquals(listOf(lift.copy(text = "New note")), repository.saved)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun personalChronicleCanBeEditedAfterFinish() = verifyEditor(raceId = "") { vm, repository ->
        repository.records.value = Response.Success(listOf(lift, finish))

        vm.updateText("Personal note")
        vm.save()
        runCurrent()
        assertEquals(listOf(lift.copy(text = "Personal note")), repository.saved)
        assertEquals(0, repository.recordListReads)
    }

    @Test
    fun returnedChronicleClearsRaceLockAndKeepsTheDraft() = verifyEditor(raceId = "race") { vm, repository ->
        vm.updateText("Черновик")
        repository.records.value = Response.Success(listOf(lift, finish))
        repository.race.value = Response.Success(Race(id = "race", chroniclesPublishedAt = publishedAt))
        runCurrent()
        assertTrue(vm.uiState.value.chroniclesPublished)
        assertFalse(vm.uiState.value.canSave)
        val original = (repository.chronicle.value as Response.Success).data
        repository.chronicle.value = Response.Success(original.copy(raceId = ""))
        runCurrent()
        assertEquals("", vm.uiState.value.raceId)
        assertFalse(vm.uiState.value.chroniclesPublished)
        assertTrue(vm.uiState.value.canSave)
        vm.save()
        runCurrent()
        assertEquals(listOf(lift.copy(text = "Черновик")), repository.saved)
    }

    @Test
    fun anOpenEditorDisablesWritesWhenAccessIsRevoked() = verifyEditor(raceId = "race") { vm, repository ->
        repository.chronicle.value = Response.Failure(AppError.NotFound)
        runCurrent()
        vm.updateText("Черновик")
        vm.save()
        vm.delete()
        runCurrent()
        assertFalse(vm.uiState.value.canSave)
        assertFalse(vm.uiState.value.canEditFields)
        assertFalse(vm.uiState.value.canDelete)
        assertEquals(emptyList(), repository.saved)
        assertEquals(emptyList(), repository.deleted)
    }

    @Test
    fun pendingWritePreventsAnotherSaveOrDelete() = verifyEditor(raceId = "race") { vm, repository ->
        repository.saveResult.value = Response.Loading()
        vm.save()
        runCurrent()
        vm.save()
        vm.delete()
        runCurrent()
        assertEquals(listOf(lift), repository.saved)
        assertEquals(emptyList(), repository.deleted)

        repository.saveResult.value = Response.Success(Unit)
        runCurrent()
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun meetKeepsLegacyNoteAndCanReplaceSelectedCrewWithManualNumber() = verifyEditor(
        raceId = "race",
        existing = lift.copy(type = HitchLogRecordType.MEET, text = "Проверили время"),
        participants = listOf(PublicParticipant(id = "crew", raceNumber = 18)),
    ) { vm, repository ->
        assertEquals(listOf("crew"), vm.uiState.value.publishedParticipants.map { it.id })
        vm.updateMeeting("crew", null)
        assertEquals("crew", vm.uiState.value.record.meetParticipantId)
        vm.updateMeeting(null, "42")
        vm.save()
        runCurrent()

        val saved = repository.saved.single()
        assertEquals("Проверили время", saved.text)
        assertEquals("42", saved.meetRawNumber)
        assertNull(saved.meetParticipantId)
    }

    @Test
    fun newCheckpointFinishPersistsLegendReferenceAndMarksTogether() = verifyEditor(
        raceId = "race",
        existing = null,
        itemType = HitchLogRecordType.FINISH,
        checkpoints = listOf(Checkpoint(id = "finish-checkpoint", code = FINISH_CODE, finishMode = FinishMode.CHECKPOINT)),
    ) { vm, repository ->
        val mark = CheckpointMark(rawNumber = "18", date = LocalDate(2026, 12, 15), time = LocalTime(18, 0))
        assertEquals(FinishMode.CHECKPOINT, vm.uiState.value.finishMode)
        assertTrue(vm.uiState.value.canSave)
        vm.updateMarks(listOf(mark))
        assertEquals(emptyList(), repository.saved)
        vm.save()
        runCurrent()

        val saved = repository.saved.single()
        assertEquals("finish-checkpoint", saved.checkpointId)
        assertEquals(listOf(mark), saved.marks)
    }

    @Test
    fun conditionFinishKeepsStoredReferenceAndRejectsMarksAfterLock() = verifyEditor(
        raceId = "race",
        existing = finish,
        checkpoints = listOf(Checkpoint(id = "condition-finish", code = FINISH_CODE, finishMode = FinishMode.CONDITION)),
    ) { vm, repository ->
        repository.records.value = Response.Success(listOf(finish))
        runCurrent()
        assertTrue(vm.uiState.value.raceFinished)
        assertEquals(FinishMode.CONDITION, vm.uiState.value.finishMode)
        vm.updateMarks(listOf(CheckpointMark(rawNumber = "18")))
        vm.save()
        runCurrent()
        assertEquals(AppError.RaceChronicleFinished, vm.uiState.value.error)

        vm.updateMarks(emptyList())
        vm.updateText("Новый комментарий")
        vm.adjustTime(1)
        vm.save()
        runCurrent()
        val saved = repository.saved.single()
        assertEquals(LocalTime(18, 1), saved.time.time)
        assertEquals("Новый комментарий", saved.text)
        assertNull(saved.checkpointId)
    }

    @Test
    fun arrivalOfServerTimestampDoesNotBlockAnOpenFinishEditor() = verifyEditor(
        raceId = "race",
        existing = finish,
    ) { vm, repository ->
        repository.records.value = Response.Success(listOf(
            finish.copy(authorUid = "crew-member", serverCreatedAt = Instant.parse("2026-12-15T18:00:00Z")),
        ))
        vm.adjustTime(1)
        vm.save()
        runCurrent()
        assertEquals(LocalTime(18, 1), repository.saved.single().time.time)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun checkpointSuggestionsFollowRaceProgressAndLaterPointsStillSave() = verifyEditor(
        raceId = "race",
        existing = null,
        itemType = HitchLogRecordType.CHECKPOINT,
        checkpoints = listOf(
            Checkpoint(id = "1", code = "1"),
            Checkpoint(id = "2a", code = "2А"),
            Checkpoint(id = "2b", code = "2Б"),
            Checkpoint(id = "floating", code = "А"),
            Checkpoint(id = "finish", code = FINISH_CODE),
        ),
    ) { vm, repository ->
        assertEquals(listOf("1", "2a", "2b", "floating"), vm.uiState.value.checkpoints.map { it.id })
        assertEquals(listOf("1", "floating"), vm.uiState.value.suggestedCheckpoints.map { it.id })

        vm.selectCheckpoint("finish")
        assertNull(vm.uiState.value.record.checkpointId)
        vm.selectCheckpoint("2b")
        val mark = CheckpointMark(rawNumber = "7", time = LocalTime(9, 0))
        vm.updateText("Марку записали")
        vm.updateMarks(listOf(mark))

        repository.records.value = Response.Success(
            listOf(lift.copy(type = HitchLogRecordType.CHECKPOINT, checkpointId = "1")),
        )
        runCurrent()
        assertEquals(listOf("2a", "2b", "floating"), vm.uiState.value.suggestedCheckpoints.map { it.id })
        assertEquals("2b", vm.uiState.value.record.checkpointId)

        vm.save()
        runCurrent()
        val saved = repository.saved.single()
        assertEquals("2b", saved.checkpointId)
        assertEquals("Марку записали", saved.text)
        assertEquals(listOf(mark), saved.marks)
    }

    @Test
    fun existingTextOnlyCheckpointCanBeEditedWithoutChangingItsReference() = verifyEditor(
        raceId = "race",
        existing = lift.copy(type = HitchLogRecordType.CHECKPOINT, text = "Переправа"),
        checkpoints = listOf(Checkpoint(id = "1", code = "1")),
    ) { vm, repository ->
        vm.adjustTime(1)
        vm.save()
        runCurrent()
        val saved = repository.saved.single()
        assertEquals("Переправа", saved.text)
        assertNull(saved.checkpointId)
    }

    @Test
    fun personalCheckpointDoesNotUseRaceLegend() = verifyEditor(
        raceId = "",
        existing = lift.copy(type = HitchLogRecordType.CHECKPOINT, text = "КП у моста"),
        checkpoints = listOf(Checkpoint(id = "1", code = "1")),
    ) { vm, repository ->
        assertTrue(vm.uiState.value.checkpoints.isEmpty())
        vm.selectCheckpoint("1")
        vm.save()
        runCurrent()
        assertEquals("КП у моста", repository.saved.single().text)
        assertNull(repository.saved.single().checkpointId)
    }

    private fun verifyEditor(
        raceId: String,
        existing: HitchLogRecord? = lift,
        itemType: HitchLogRecordType = existing?.type ?: HitchLogRecordType.LIFT,
        checkpoints: List<Checkpoint> = emptyList(),
        participants: List<PublicParticipant> = emptyList(),
        verify: TestScope.(EditRecordViewModel, RecordRepository) -> Unit,
    ) = runTest {
        val repository = RecordRepository(raceId, existing)
        val wasLoggingDebug = KmLogging.isLoggingDebug
        val wasLoggingError = KmLogging.isLoggingError
        KmLogging.isLoggingDebug = false
        KmLogging.isLoggingError = false
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val vm = EditRecordViewModel(
                repository, "log", existing?.id, itemType,
                observePublicParticipants = { flowOf(Response.Success(participants)) },
                observeCheckpoints = { flowOf(Response.Success(checkpoints)) },
                observeRace = { repository.race },
            )
            try {
                runCurrent()
                verify(vm, repository)
            } finally {
                vm.viewModelScope.cancel()
                runCurrent()
            }
        } finally {
            Dispatchers.resetMain()
            KmLogging.isLoggingDebug = wasLoggingDebug
            KmLogging.isLoggingError = wasLoggingError
        }
    }

    private class RecordRepository(raceId: String, private val existing: HitchLogRecord?) : Repository {
        val chronicle = MutableStateFlow<Response<HitchLog>>(
            Response.Success(HitchLog(id = "log", raceId = raceId, timeZone = "UTC")),
        )
        val race = MutableStateFlow<Response<Race>>(Response.Success(Race(id = raceId)))
        val records = MutableStateFlow<Response<List<HitchLogRecord>>>(Response.Success(listOf(lift)))
        val saved = mutableListOf<HitchLogRecord>()
        val deleted = mutableListOf<HitchLogRecord>()
        val saveResult = MutableStateFlow<Response<Unit>>(Response.Success(Unit))
        var recordListReads = 0
            private set

        override fun getLog(logId: String) = chronicle
        override fun getLogRecords(logId: String) = records.also { recordListReads++ }
        override fun getRecord(logId: String, recordId: String) = flowOf(Response.Success(checkNotNull(existing)))
        override fun saveRecord(logId: String, record: HitchLogRecord) = saveResult.also { saved.add(record) }
        override fun deleteRecord(logId: String, record: HitchLogRecord) =
            flowOf(Response.Success(Unit)).also { deleted.add(record) }

        override fun getLogs() = error("Unexpected repository call")
        override fun addLog(log: HitchLog) = error("Unexpected repository call")
        override fun updateLog(log: HitchLog) = error("Unexpected repository call")
        override fun deleteLog(id: String) = error("Unexpected repository call")
        override fun addRecord(logId: String, record: HitchLogRecord) = error("Unexpected repository call")
        override fun updateRecord(logId: String, record: HitchLogRecord) = error("Unexpected repository call")
        override fun getRecordHistory(logId: String, recordId: String) = error("Unexpected repository call")
        override fun getLogHistory(logId: String) = error("Unexpected repository call")
    }

    private companion object {
        val publishedAt = Instant.parse("2026-12-16T00:00:00Z")
        val lift = HitchLogRecord(
            id = "lift",
            type = HitchLogRecordType.LIFT,
            time = LocalDateTime(2026, 12, 15, 8, 0),
        )
        val finish = HitchLogRecord(
            id = "finish",
            type = HitchLogRecordType.FINISH,
            time = LocalDateTime(2026, 12, 15, 18, 0),
        )
    }
}
