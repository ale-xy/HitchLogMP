package org.gmautostop.hitchlogmp.console.publicrace

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import org.gmautostop.hitchlogmp.domain.model.race.PublicRaceSnapshot
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.storage.storage

sealed interface PublicRaceState {
    data object Loading : PublicRaceState
    data object Missing : PublicRaceState
    data class Loaded(val snapshot: PublicRaceSnapshot) : PublicRaceState
    data class Error(val message: String) : PublicRaceState
}

/** Observes exactly one document: publicRaces/{raceId}. */
class PublicRaceStore(private val races: RaceRepository) {
    fun observe(raceId: String): Flow<PublicRaceState> = races.observePublicRace(raceId)
        .onStart { emit(Response.Loading()) }
        .map { response ->
            when (response) {
                is Response.Loading -> PublicRaceState.Loading
                is Response.Failure -> PublicRaceState.Error(response.error.displayMessage)
                is Response.Success -> response.data?.let(PublicRaceState::Loaded) ?: PublicRaceState.Missing
            }
        }

    /** Resolves the optional GPX/KML Storage path to its download URL. */
    fun observeMapFileUrl(path: String): Flow<String?> = flow {
        emit(runCatching { Firebase.storage.reference.child(path).getDownloadUrl() }.getOrNull())
    }
}
