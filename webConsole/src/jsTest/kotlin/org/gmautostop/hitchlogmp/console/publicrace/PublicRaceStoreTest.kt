package org.gmautostop.hitchlogmp.console.publicrace

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.gmautostop.hitchlogmp.console.races.FakeRaceRepository
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.race.PublicRaceInfo
import org.gmautostop.hitchlogmp.domain.model.race.PublicRaceSnapshot
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant

class PublicRaceStoreTest {
    private val repository = FakeRaceRepository()
    private val store = PublicRaceStore(repository)

    @Test
    fun snapshotLoadsFromThePublicRaceDocument() = runTest {
        val snapshot = PublicRaceSnapshot("r1", PublicRaceInfo(name = "Гонка №185"), updatedAt = Instant.fromEpochSeconds(10))
        repository.publicRace.value = Response.Success(snapshot)

        val state = store.observe("r1").first { it !is PublicRaceState.Loading }

        assertEquals(PublicRaceState.Loaded(snapshot), state)
        assertEquals(listOf("observePublicRace:r1"), repository.calls)
    }

    @Test
    fun missingSnapshotAndLoadFailureAreRepresented() = runTest {
        assertEquals(PublicRaceState.Missing, store.observe("r1").first { it !is PublicRaceState.Loading })

        repository.publicRace.value = Response.Failure(AppError.NetworkError("offline"))
        val error = store.observe("r1").first { it !is PublicRaceState.Loading }
        assertEquals(PublicRaceState.Error("offline"), error)
        assertIs<PublicRaceState.Error>(error)
    }
}
