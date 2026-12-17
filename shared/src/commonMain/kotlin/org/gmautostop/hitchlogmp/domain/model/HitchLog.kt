package org.gmautostop.hitchlogmp.domain.model

import dev.gitlive.firebase.firestore.BaseTimestamp
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.serialization.Serializable

@Serializable
data class HitchLog(
    var id: String = "",
    val userId: String = "",
    val raceId: String = "",
    val teamId: String = "",
    val name: String = "",
    val creationTime: Timestamp = Timestamp.now(),
    val team: String? = null,
    val comment: String? = null,
    val startDate: Timestamp? = null,
    val endDate: Timestamp? = null,
    val color: LogColor = LogColor.BLUE,
    /**
     * IANA time zone id ("Europe/Moscow") in which the chronicle's times are shown and entered.
     * Optional in Firestore: null for chronicles created before the field existed — they use
     * the device zone (see chronicleTimeZone). Records store moments (Timestamp), so changing
     * the zone changes only how they are shown.
     */
    val timeZone: String? = null,
    /**
     * Race chronicle (stage 2): [raceId] is not empty, [participantId] is the crew in the race and
     * [memberUids] are the crew's linked accounts (copied from the participant; they read and write
     * the chronicle). Personal chronicles have raceId "" and no members — [userId] is the owner.
     * Only a crew management transaction can return a linked original to personal use.
     */
    val participantId: String? = null,
    val memberUids: List<String> = emptyList(),
    /** Present on chronicles created/attached by reservation-aware clients. */
    val chronicleReservationId: String? = null,
    val lastRecordSync: RecordSync? = null,
) {
    val isRaceLog: Boolean get() = raceId.isNotEmpty()
}

/** Server acceptance of a record change, with the matching record and history entry. */
@Serializable
data class RecordSync(
    val acceptedAt: BaseTimestamp?,
    val recordId: String,
    val historyId: String,
)
