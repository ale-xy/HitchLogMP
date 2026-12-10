package org.gmautostop.hitchlogmp.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class RetryWithBackoffTest {

    private class Denied : Exception("permission-denied")
    private class OtherError : Exception("unavailable")

    private val policy = BackoffPolicy(
        initialDelay = 100.milliseconds,
        maxDelay = 400.milliseconds,
        maxRetries = 4,
        resetAfter = 10.seconds,
    )

    /** Upstream whose attempt number N (1-based) behaves as [attempt] says; counts subscriptions. */
    private class Upstream(private val attempt: suspend FlowCollector<Int>.(Int) -> Unit) {
        var subscriptions = 0
            private set
        val flow: Flow<Int> = flow { attempt(++subscriptions) }
    }

    private fun TestScope.retrying(upstream: Upstream, policy: BackoffPolicy = this@RetryWithBackoffTest.policy) =
        upstream.flow.retryWithBackoff(
            policy = policy,
            timeSource = testScheduler.timeSource,
            shouldRetry = { it is Denied },
        )

    @Test
    fun delaysGrowExponentiallyUpToTheMaximum() {
        val delays = (0..5).map { policy.delayFor(it).inWholeMilliseconds }
        assertEquals(listOf(100L, 200L, 400L, 400L, 400L, 400L), delays)
    }

    @Test
    fun defaultPolicyGivesUpWithinHalfAMinute() {
        val default = BackoffPolicy()
        val total = (0 until default.maxRetries).sumOf { default.delayFor(it).inWholeMilliseconds }
        assertEquals(250L, default.delayFor(0).inWholeMilliseconds)
        assertTrue(total in 20_000L..30_000L, "total retry time $total ms")
    }

    @Test
    fun resubscribesAfterPermissionDeniedUntilTheQuerySucceeds() = runTest {
        val upstream = Upstream { n ->
            if (n < 3) throw Denied()
            emit(1)
            emit(2)
        }

        assertEquals(listOf(1, 2), retrying(upstream).toList())
        assertEquals(3, upstream.subscriptions)
        assertEquals(100L + 200L, currentTime)
    }

    @Test
    fun givesUpAfterMaxRetriesAndPassesTheErrorOn() = runTest {
        val upstream = Upstream { throw Denied() }

        assertFailsWith<Denied> { retrying(upstream).collect() }
        assertEquals(policy.maxRetries + 1, upstream.subscriptions)
        assertEquals(100L + 200L + 400L + 400L, currentTime)
    }

    @Test
    fun otherErrorsAreNotRetried() = runTest {
        val upstream = Upstream { throw OtherError() }

        assertFailsWith<OtherError> { retrying(upstream).collect() }
        assertEquals(1, upstream.subscriptions)
        assertEquals(0L, currentTime)
    }

    @Test
    fun valuesBeforeTheFailureAreDeliveredButDoNotResetTheRetries() = runTest {
        // A snapshot listener emits from the local cache, then the server denies it.
        val upstream = Upstream { emit(it); throw Denied() }
        val received = mutableListOf<Int>()

        assertFailsWith<Denied> { retrying(upstream).collect { received += it } }
        assertEquals(listOf(1, 2, 3, 4, 5), received)
        assertEquals(policy.maxRetries + 1, upstream.subscriptions)
    }

    @Test
    fun anAttemptThatWorkedForResetAfterStartsANewSeries() = runTest {
        val shortPolicy = policy.copy(maxRetries = 2)
        val upstream = Upstream { n ->
            emit(n)
            if (n == 3) delay(10.seconds) // worked for a while, then denied (e.g. log deleted elsewhere)
            throw Denied()
        }

        assertFailsWith<Denied> { retrying(upstream, shortPolicy).collect() }
        // 1, 2 fail fast (2 retries used); 3 is long-lived: the series resets, 4 and 5 use 2 retries.
        assertEquals(5, upstream.subscriptions)
    }

    @Test
    fun cancellationStopsTheRetries() = runTest {
        val upstream = Upstream { throw Denied() }

        val job = launch { retrying(upstream).collect() }
        advanceTimeBy(150) // first retry done, waiting 200 ms for the second
        assertEquals(2, upstream.subscriptions)
        job.cancel()
        advanceUntilIdle()

        assertEquals(2, upstream.subscriptions)
        assertTrue(job.isCancelled)
    }

    @Test
    fun downstreamErrorsAreNotRetried() = runTest {
        val upstream = Upstream { emit(it) }

        assertFailsWith<Denied> { retrying(upstream).collect { throw Denied() } }
        assertEquals(1, upstream.subscriptions)
    }
}
