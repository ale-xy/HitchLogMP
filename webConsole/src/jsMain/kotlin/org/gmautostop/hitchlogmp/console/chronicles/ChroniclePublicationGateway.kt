package org.gmautostop.hitchlogmp.console.chronicles

import kotlin.time.Instant

data class ChroniclePublication(
    val calculatedAt: Instant?,
    val scheduledAt: Instant?,
    val publishedAt: Instant?,
)

interface ChroniclePublicationGateway {
    suspend fun get(raceId: String): ChroniclePublication
    suspend fun schedule(raceId: String, at: Instant): ChroniclePublication
    suspend fun republish(raceId: String, participantId: String)
}
