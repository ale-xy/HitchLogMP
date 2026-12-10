package org.gmautostop.hitchlogmp.console.logs

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import org.gmautostop.hitchlogmp.domain.repository.Repository

/**
 * The signed-in user's chronicles (read-only). The flow is cold: the screen collects it while
 * it is shown, so the Firestore listener lives exactly as long as the screen.
 */
class LogListStore(
    private val repository: Repository,
    private val deviceTimeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    fun observe(): Flow<LogListState> =
        repository.getLogs().map { it.toLogListState(deviceTimeZone()) }
}
