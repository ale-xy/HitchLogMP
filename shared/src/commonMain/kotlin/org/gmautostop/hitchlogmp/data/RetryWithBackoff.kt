package org.gmautostop.hitchlogmp.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * How a failed subscription is re-attached: exponential delays from [initialDelay], doubling up to
 * [maxDelay], at most [maxRetries] retries in a row (defaults: 0.25, 0.5, 1, 2, then 4 s — about
 * 28 s in total before giving up). A subscription that worked for [resetAfter]
 * before failing starts a new series (the failure is not part of the previous one).
 */
internal data class BackoffPolicy(
    val initialDelay: Duration = 250.milliseconds,
    val maxDelay: Duration = 4.seconds,
    val maxRetries: Int = 10,
    val resetAfter: Duration = 1.minutes,
) {
    init {
        require(initialDelay.isPositive() && maxDelay >= initialDelay) { "Invalid delays: $this" }
        require(maxRetries >= 0) { "maxRetries must be >= 0: $this" }
    }

    /** Delay before retry number [retry] (0-based). */
    fun delayFor(retry: Int): Duration {
        var result = initialDelay
        repeat(retry) {
            result *= 2
            if (result >= maxDelay) return maxDelay
        }
        return result
    }
}

/**
 * Re-collects the upstream flow when it fails with an error accepted by [shouldRetry], waiting
 * [BackoffPolicy.delayFor] between attempts. Other errors, and the error after
 * [BackoffPolicy.maxRetries] retries in a row, are passed downstream unchanged.
 *
 * Values emitted before a failure stay delivered (the screen keeps showing them while retrying).
 * A retry series is reset when the failed attempt had run for at least [BackoffPolicy.resetAfter]:
 * emissions alone do not reset it, because a snapshot listener emits from the local cache before
 * the server denies it, and a genuinely forbidden query must not retry forever.
 *
 * Cancellation of the collector stops the retries (the delay is cancellable).
 * Exceptions thrown downstream are not retried ([retryWhen] keeps exception transparency).
 */
internal fun <T> Flow<T>.retryWithBackoff(
    policy: BackoffPolicy = BackoffPolicy(),
    timeSource: TimeSource = TimeSource.Monotonic,
    onRetry: (cause: Throwable, retry: Int, delay: Duration) -> Unit = { _, _, _ -> },
    shouldRetry: (Throwable) -> Boolean,
): Flow<T> {
    val upstream = this
    return flow {
        var retries = 0
        var attemptStart = timeSource.markNow()
        emitAll(
            upstream
                .onStart { attemptStart = timeSource.markNow() }
                .retryWhen { cause, _ ->
                    if (!shouldRetry(cause)) return@retryWhen false
                    if (attemptStart.elapsedNow() >= policy.resetAfter) retries = 0
                    if (retries >= policy.maxRetries) return@retryWhen false
                    val delayTime = policy.delayFor(retries)
                    retries++
                    onRetry(cause, retries, delayTime)
                    delay(delayTime)
                    true
                }
        )
    }
}
