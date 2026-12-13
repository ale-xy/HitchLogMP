package org.gmautostop.hitchlogmp.console.participants

import org.gmautostop.hitchlogmp.console.races.formatDateTime
import org.gmautostop.hitchlogmp.console.races.zone
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.toPublic
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.races.toConsoleError
import org.gmautostop.hitchlogmp.domain.repository.Response

/** Pure function to check if participants have changed since last publish. */
fun hasParticipantsChanged(
    current: List<Participant>,
    published: List<PublicParticipant>,
): Boolean {
    return current.map { it.toPublic() }.toSet() != published.toSet()
}

/** Validates a crew number and checks uniqueness within this race. */
fun validateCrewNumber(value: String, participants: List<Participant>, participantId: String? = null): String? {
    val number = value.trim().toIntOrNull()
    if (number == null || number < 1) return Strings.invalidCrewNumber
    return if (participants.any { it.id != participantId && it.raceNumber == number }) Strings.crewNumberTaken else null
}

/** Pure function to format published timestamp for display. */
fun formatPublishedAt(race: Race): String? {
    return race.participantsPublishedAt?.formatDateTime(race.zone())?.replaceFirst(" ", " в ")
}

/** Computes the participants content from raw data. */
fun computeParticipantsContent(
    race: Race,
    participants: Response<List<Participant>>,
    publicParticipants: Response<List<PublicParticipant>>,
): ParticipantsContent = when (participants) {
    is Response.Loading -> ParticipantsContent.Loading
    is Response.Failure -> ParticipantsContent.Error(participants.error.toConsoleError())
    is Response.Success -> when (publicParticipants) {
        is Response.Loading -> ParticipantsContent.Loading
        is Response.Failure -> ParticipantsContent.Error(publicParticipants.error.toConsoleError())
        is Response.Success -> computeParticipantsContent(race, participants.data, publicParticipants.data)
    }
}

/** Computes the participants content from loaded data. */
fun computeParticipantsContent(
    race: Race,
    participants: List<Participant>,
    publicParticipants: List<PublicParticipant>,
): ParticipantsContent {
    val rows = participants.sortedBy { it.raceNumber ?: Int.MAX_VALUE }.map { it.toRow() }
    val hasParticipants = rows.isNotEmpty()
    val participantsPublishedAt = formatPublishedAt(race)
    val canPublish = hasParticipants && hasParticipantsChanged(participants, publicParticipants)

    return if (hasParticipants) {
        ParticipantsContent.Loaded(rows, participantsPublishedAt, canPublish)
    } else {
        ParticipantsContent.Empty(canPublish = false)
    }
}
