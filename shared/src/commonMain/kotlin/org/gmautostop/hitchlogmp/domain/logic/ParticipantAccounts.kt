package org.gmautostop.hitchlogmp.domain.logic

import org.gmautostop.hitchlogmp.domain.model.race.Participant

/**
 * The participant to store when managers save [edited] over [stored] (null — a new participant).
 * Accounts (`members[i].uid`) are taken from [stored] by member position and never from [edited]:
 * they change only by linking by invite code or unlinking, so a stale copy in the console cannot
 * undo a link made meanwhile by another arbiter. A member removed from the end of the list drops
 * its account.
 */
fun keepLinkedAccounts(edited: Participant, stored: Participant?): Participant =
    edited.copy(
        members = edited.members.mapIndexed { i, member -> member.copy(uid = stored?.members?.getOrNull(i)?.uid) },
    )
