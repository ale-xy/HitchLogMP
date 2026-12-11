package org.gmautostop.hitchlogmp.console.races

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Result of a one-shot repository operation: its first non-Loading value. */
suspend fun <T> Flow<Response<T>>.awaitResult(): Response<T> = first { it !is Response.Loading }

/**
 * Current time, once a minute: «Идёт» and «Судейство» follow the clock (effectiveStatus), so lists
 * and settings re-evaluate them while open.
 */
fun minuteTicker(clock: Clock = Clock.System): Flow<Instant> = flow {
    while (true) {
        emit(clock.now())
        delay(1.minutes)
    }
}
