package org.gmautostop.hitchlogmp.domain.logic

import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceCancellation

fun canDeleteRace(race: Race, uid: String): Boolean =
    race.createdBy == uid && race.cancellation != RaceCancellation.IN_PROGRESS

fun canCancelRace(race: Race, uid: String): Boolean =
    race.createdBy == uid && !race.deleting && race.cancellation != RaceCancellation.COMPLETED
