package org.gmautostop.hitchlogmp.domain.model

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
)
