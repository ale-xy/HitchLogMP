package org.gmautostop.hitchlogmp.data.race

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import kotlinx.serialization.Serializable
import org.gmautostop.hitchlogmp.data.FirestoreHitchLogRecord
import org.gmautostop.hitchlogmp.domain.model.race.RACE_TIME_ZONE
import org.gmautostop.hitchlogmp.domain.repository.PublishedChronicle
import org.gmautostop.hitchlogmp.domain.repository.PublishedChronicleRepository

internal class FirestorePublishedChronicleRepository : PublishedChronicleRepository {
    private val races = Firebase.firestore.collection("races")

    override fun observeDirectory(raceId: String) =
        races.document(raceId).collection("publicChronicleDirectory").document("current").snapshots
            .map { snapshot -> if (snapshot.exists) snapshot.data<Directory>().participantIds.toSet() else null }
            .catch { emit(null) }

    override fun observeChronicle(raceId: String, participantId: String) =
        races.document(raceId).collection("publishedChronicles").document(participantId).snapshots
            .map { snapshot -> if (snapshot.exists) snapshot.data<Chronicle>().toPublic() else null }
            .catch { emit(null) }

    @Serializable
    private data class Directory(val participantIds: List<String>)

    @Serializable
    private data class Chronicle(
        val raceNumber: Int? = null,
        val leaderName: String? = null,
        val followerNames: List<String> = emptyList(),
        val timeZone: String = RACE_TIME_ZONE,
        val records: List<FirestoreHitchLogRecord> = emptyList(),
    ) {
        fun toPublic(): PublishedChronicle {
            val zone = runCatching { TimeZone.of(timeZone) }.getOrElse { TimeZone.of(RACE_TIME_ZONE) }
            return PublishedChronicle(
                raceNumber,
                (listOfNotNull(leaderName) + followerNames).filter(String::isNotBlank),
                records.filterNot { it.deleted }.map { it.toHitchLogRecord(zone) },
            )
        }
    }
}
