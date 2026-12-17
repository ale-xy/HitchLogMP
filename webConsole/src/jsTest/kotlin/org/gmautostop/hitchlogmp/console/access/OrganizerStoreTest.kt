package org.gmautostop.hitchlogmp.console.access

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.races.FakeProfileRepository
import org.gmautostop.hitchlogmp.domain.model.race.InviteCodeOwner
import kotlin.test.*

class OrganizerStoreTest {
    @Test
    fun confirmsOnlyCurrentLookupAndWaitsForServer() = runTest(UnconfinedTestDispatcher()) {
        val profiles = FakeProfileRepository()
        val owner = InviteCodeOwner("target", "")
        profiles.codes = mapOf("ABCDEFGH" to owner)
        val gate = CompletableDeferred<Unit>()
        val calls = mutableListOf<Pair<String, String>>()
        val store = OrganizerStore(this, profiles) { code, uid ->
            calls += code to uid
            gate.await()
        }
        store.edit("abcd-efgh")
        store.find()
        assertEquals(owner, store.form.value.owner)
        store.edit("ABCDEFGH")
        store.confirm()
        assertTrue(calls.isEmpty())
        store.find()
        store.confirm()
        store.confirm()
        assertEquals(listOf("ABCDEFGH" to "target"), calls)
        assertTrue(store.form.value.busy)
        assertNull(store.form.value.message)
        gate.complete(Unit)
        assertEquals(Strings.organizerGranted, store.form.value.message)
    }

    @Test
    fun requiresNewLookupAfterFailure() = runTest(UnconfinedTestDispatcher()) {
        val profiles = FakeProfileRepository()
        profiles.codes = mapOf("ABCDEFGH" to InviteCodeOwner("target", "Name"))
        val store = OrganizerStore(this, profiles) { _, _ -> throw js("new Error('stale')").unsafeCast<Throwable>() }
        store.edit("ABCDEFGH")
        store.find()
        store.confirm()
        assertNull(store.form.value.owner)
        assertEquals(Strings.accountFailure, store.form.value.message)
        assertFalse(store.form.value.busy)
        store.find()
        assertEquals("target", store.form.value.owner?.uid)
        assertNull(store.form.value.message)
    }
}
