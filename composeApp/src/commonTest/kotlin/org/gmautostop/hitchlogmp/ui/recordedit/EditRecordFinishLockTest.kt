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
import kotlinx.datetime.LocalDateTime
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.lighthousegames.logging.KmLogging
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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

    private fun verifyEditor(
        raceId: String,
        verify: TestScope.(EditRecordViewModel, RecordRepository) -> Unit,
    ) = runTest {
        val repository = RecordRepository(raceId)
        val wasLoggingDebug = KmLogging.isLoggingDebug
        val wasLoggingError = KmLogging.isLoggingError
        KmLogging.isLoggingDebug = false
        KmLogging.isLoggingError = false
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val vm = EditRecordViewModel(repository, "log", lift.id, lift.type) {
                error("Checking this mutation does not need the legend")
            }
            try {
                runCurrent()
                verify(vm, repository)
            } finally {
                vm.viewModelScope.cancel()
            }
        } finally {
            Dispatchers.resetMain()
            KmLogging.isLoggingDebug = wasLoggingDebug
            KmLogging.isLoggingError = wasLoggingError
        }
    }

    private class RecordRepository(raceId: String) : Repository {
        private val log = HitchLog(id = "log", raceId = raceId, timeZone = "UTC")
        val records = MutableStateFlow<Response<List<HitchLogRecord>>>(Response.Success(listOf(lift)))
        val saved = mutableListOf<HitchLogRecord>()
        val deleted = mutableListOf<HitchLogRecord>()
        val saveResult = MutableStateFlow<Response<Unit>>(Response.Success(Unit))
        var recordListReads = 0
            private set

        override fun getLog(logId: String) = flowOf(Response.Success(log))
        override fun getLogRecords(logId: String) = records.also { recordListReads++ }
        override fun getRecord(logId: String, recordId: String) = flowOf(Response.Success(lift))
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
