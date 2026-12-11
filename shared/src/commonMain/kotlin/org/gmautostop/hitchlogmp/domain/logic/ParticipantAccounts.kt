package org.gmautostop.hitchlogmp.domain.logic

import org.gmautostop.hitchlogmp.domain.model.race.Participant

/**
 * Gives every member without an id a new one ([newId]); fails on duplicate ids. Ids are what
 * linked accounts follow ([keepLinkedAccounts]).
 */
fun Participant.withMemberIds(newId: () -> String): Participant {
    val withIds = copy(members = members.map { if (it.id.isBlank()) it.copy(id = newId()) else it })
    val ids = withIds.members.map { it.id }
    require(ids.toSet().size == ids.size) { "Duplicate crew member ids in participant $id: $ids" }
    return withIds
}

/**
 * The participant to store when managers save [edited] over [stored] (null — a new participant).
 * Accounts (`members[].uid`) are taken from [stored] by member id and never from [edited]: they
 * change only by linking by invite code or unlinking, so a stale copy in the console cannot undo a
 * link made meanwhile by another arbiter, and removing or reordering members never moves an account
 * to another person. A removed member drops its account; a new member (id not in [stored]) has none.
 */
fun keepLinkedAccounts(edited: Participant, stored: Participant?): Participant {
    val storedUids = stored?.members.orEmpty().filter { it.id.isNotBlank() }.associate { it.id to it.uid }
    return edited.copy(members = edited.members.map { member -> member.copy(uid = storedUids[member.id]) })
}
