package org.gmautostop.hitchlogmp.console.chronicles

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ChroniclePublicationStoreTest {
    init { js("require('@js-joda/timezone')") }

    private val calculated = Instant.parse("2026-12-15T20:00:00Z")

    @Test
    fun scheduleUsesRaceZoneAndRejectsEarlierTime() = runTest {
        val gateway = TestPublicationGateway(ChroniclePublication(calculated, calculated, null))
        val store = ChroniclePublicationStore("race", gateway, backgroundScope)
        store.load()
        store.openSchedule("Europe/Moscow")
        val form = assertIs<PublicationDialog.Schedule>(store.state.value.dialog).form
        assertEquals("2026-12-15", form.date)
        assertEquals("23:00", form.time)

        store.changeTime("22:59")
        store.submit()
        assertEquals(PublicationFailure.TOO_EARLY, store.state.value.failure)
        assertEquals(0, gateway.scheduleCalls.size)

        store.changeTime("23:15")
        store.submit()
        store.submit()
        assertTrue(store.state.value.busy)
        runCurrent()
        val scheduled = Instant.parse("2026-12-15T20:15:00Z")
        assertEquals(listOf("race" to scheduled), gateway.scheduleCalls)
        assertEquals(scheduled, store.state.value.publication?.scheduledAt)
        assertNull(store.state.value.dialog)
    }

    @Test
    fun rejectedRepublishCanRetryAndTakesOnlyOneRequestAtATime() = runTest {
        val gateway = TestPublicationGateway(ChroniclePublication(calculated, calculated, calculated))
        val store = ChroniclePublicationStore("race", gateway, backgroundScope)
        store.load()
        store.openRepublish("crew", 4)
        assertEquals(PublicationDialog.Republish("crew", 4), store.state.value.dialog)
        gateway.refresh = CompletableDeferred()
        store.submit()
        runCurrent()
        store.submit()
        assertEquals(listOf("race" to "crew"), gateway.republishCalls)
        gateway.refresh.completeExceptionally(IllegalStateException("denied"))
        runCurrent()
        assertEquals(PublicationFailure.REPUBLISH, store.state.value.failure)
        assertFalse(store.state.value.busy)
        assertIs<PublicationDialog.Republish>(store.state.value.dialog)

        gateway.refresh = CompletableDeferred(Unit)
        store.submit()
        runCurrent()
        assertEquals(2, gateway.republishCalls.size)
        assertNull(store.state.value.dialog)
    }

    private class TestPublicationGateway(private val initial: ChroniclePublication) : ChroniclePublicationGateway {
        var refresh = CompletableDeferred(Unit)
        val scheduleCalls = mutableListOf<Pair<String, Instant>>()
        val republishCalls = mutableListOf<Pair<String, String>>()

        override suspend fun get(raceId: String) = initial

        override suspend fun schedule(raceId: String, at: Instant): ChroniclePublication {
            scheduleCalls += raceId to at
            return initial.copy(scheduledAt = at)
        }

        override suspend fun republish(raceId: String, participantId: String) {
            republishCalls += raceId to participantId
            refresh.await()
        }
    }
}
