package org.gmautostop.hitchlogmp.domain.logic

import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus

/**
 * A race is deleted only by its creator and only as a draft (firestore.rules, `races/{raceId}`
 * delete): a published race may already have chronicles. Checked before any write, so a refused
 * delete leaves the race and its subcollections untouched.
 */
fun canDeleteRace(race: Race, uid: String): Boolean =
    race.createdBy == uid && race.status == RaceStatus.DRAFT
