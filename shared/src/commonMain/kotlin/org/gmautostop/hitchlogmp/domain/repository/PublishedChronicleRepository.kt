package org.gmautostop.hitchlogmp.domain.repository

import kotlinx.coroutines.flow.Flow
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecord

data class PublishedChronicle(
    val raceNumber: Int?,
    val crewNames: List<String>,
    val records: List<HitchLogRecord>,
)

interface PublishedChronicleRepository {
    fun observeDirectory(raceId: String): Flow<Set<String>?>
    fun observeChronicle(raceId: String, participantId: String): Flow<PublishedChronicle?>
}
