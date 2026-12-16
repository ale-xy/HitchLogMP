package org.gmautostop.hitchlogmp.console.access

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.take
import org.gmautostop.hitchlogmp.console.races.ConsoleError
import org.gmautostop.hitchlogmp.console.races.toConsoleError
import org.gmautostop.hitchlogmp.console.session.ConsoleAuth
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.domain.repository.RoleRepository

/** Who may use the console (design: NoAccess for the rest). */
sealed interface AccessState {
    data object Loading : AccessState

    /** An organizer (may create races) or an arbiter/creator of at least one race. */
    data class Granted(val isOrganizer: Boolean, val managedRaces: List<Race> = emptyList()) : AccessState

    /** Signed in, but neither an organizer nor a manager of any race. */
    data object Denied : AccessState

    data class Error(val error: ConsoleError) : AccessState
}

/**
 * Organizers (`roles/{uid}.organizer`) and managers of a race (its creator or arbiters) get in;
 * anyone else sees «Нет доступа». A failure of one source does not deny access the other grants.
 */
fun accessStateOf(organizer: Response<Boolean>, races: Response<List<Race>>): AccessState {
    val isOrganizer = (organizer as? Response.Success)?.data
    val managed = (races as? Response.Success)?.data
    return when {
        isOrganizer == true -> AccessState.Granted(isOrganizer = true, managedRaces = managed.orEmpty())
        !managed.isNullOrEmpty() -> AccessState.Granted(isOrganizer = false, managedRaces = managed)
        organizer is Response.Failure -> AccessState.Error(organizer.error.toConsoleError())
        races is Response.Failure -> AccessState.Error(races.error.toConsoleError())
        isOrganizer == false && managed != null -> AccessState.Denied
        else -> AccessState.Loading
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AccessStore(
    private val auth: ConsoleAuth,
    private val roleRepository: RoleRepository,
    private val raceRepository: RaceRepository,
) {
    /**
     * Access of [userId], live (an arbiter removed from their last race loses access). Waits until
     * the repositories see [userId]: right after sign-in they may still report the signed-out state
     * (not an organizer, no races), which must not flash «Нет доступа».
     */
    fun observe(userId: String): Flow<AccessState> =
        auth.repositoryUserIds
            .filter { it == userId }
            .take(1)
            .flatMapLatest {
                combine(
                    roleRepository.observeIsOrganizer().onStart { emit(Response.Loading()) },
                    raceRepository.observeManagedRaces().onStart { emit(Response.Loading()) },
                    ::accessStateOf,
                )
            }
}
