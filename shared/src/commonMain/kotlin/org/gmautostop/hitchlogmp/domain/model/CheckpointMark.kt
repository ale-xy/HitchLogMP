package org.gmautostop.hitchlogmp.domain.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.serialization.Serializable

/** Information transcribed from another participant's mark at a checkpoint. */
@Serializable
data class CheckpointMark(
    val participantId: String? = null,
    val rawNumber: String? = null,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    /** Rest already used by the other participant, in minutes. */
    val restUsed: Int? = null,
    val restParts: Int? = null,
    val crewNumber: String? = null,
)
