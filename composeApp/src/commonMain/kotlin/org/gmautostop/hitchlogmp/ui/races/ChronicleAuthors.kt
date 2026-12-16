package org.gmautostop.hitchlogmp.ui.races

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response

data class ChronicleAuthor(val name: String, val isLeader: Boolean)

internal fun Participant?.chronicleAuthors(): Map<String, ChronicleAuthor> =
    this?.takeIf { it.members.size > 1 }?.members.orEmpty().mapNotNull { member ->
        val uid = member.uid?.takeIf(String::isNotBlank)
        val name = member.name.trim()
        if (uid == null || name.isEmpty()) null else uid to ChronicleAuthor(name, member.role == MemberRole.LEADER)
    }.toMap()

internal fun authorInitials(name: String): String =
    name.split(Regex("\\s+")).filter(String::isNotBlank).take(2).joinToString("") { it.first().uppercase() }

@OptIn(ExperimentalCoroutinesApi::class)
internal fun Repository.observeChronicleAuthors(logId: String, races: RaceRepository) =
    getLog(logId).map { (it as? Response.Success)?.data }
        .distinctUntilChanged()
        .flatMapLatest { log ->
            if (log == null || !log.isRaceLog) flowOf(emptyMap()) else {
                races.observeMyParticipant(log.raceId).map { response ->
                    (response as? Response.Success)?.data
                        ?.takeIf { it.id == log.participantId }
                        .chronicleAuthors()
                }
            }
        }
        .distinctUntilChanged()
