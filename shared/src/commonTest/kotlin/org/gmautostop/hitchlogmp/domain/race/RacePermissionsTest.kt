package org.gmautostop.hitchlogmp.domain.race

import org.gmautostop.hitchlogmp.domain.logic.canDeleteRace
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RacePermissionsTest {

    private val draft = Race(id = "r1", createdBy = "org", arbiters = listOf("arb"), status = RaceStatus.DRAFT)

    @Test
    fun `the creator deletes a draft`() {
        assertTrue(canDeleteRace(draft, "org"))
    }

    @Test
    fun `arbiters and others never delete`() {
        assertFalse(canDeleteRace(draft, "arb"))
        assertFalse(canDeleteRace(draft, "stranger"))
    }

    @Test
    fun `the creator can request deletion of an empty published or closed race`() {
        assertTrue(canDeleteRace(draft.copy(status = RaceStatus.PUBLISHED), "org"))
        assertTrue(canDeleteRace(draft.copy(status = RaceStatus.CLOSED), "org"))
    }
}
