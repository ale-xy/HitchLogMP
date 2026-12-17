package org.gmautostop.hitchlogmp.console.chronicles

import kotlinx.coroutines.await
import kotlin.js.json
import kotlin.time.Instant

class ChroniclePublicationClient : ChroniclePublicationGateway {
    private val call by lazy {
        httpsCallable(getFunctions(js("undefined"), "europe-west1"), "chroniclePublication")
    }

    override suspend fun get(raceId: String): ChroniclePublication =
        decode(call(json("action" to "get", "raceId" to raceId)).await().data)

    override suspend fun schedule(raceId: String, at: Instant): ChroniclePublication =
        decode(call(json("action" to "schedule", "raceId" to raceId, "publishAt" to at.toEpochMilliseconds().toDouble())).await().data)

    override suspend fun republish(raceId: String, participantId: String) {
        call(json("action" to "republish", "raceId" to raceId, "participantId" to participantId)).await()
    }

    private fun decode(value: dynamic) = ChroniclePublication(
        calculatedAt = readInstant(value.calculatedAt),
        scheduledAt = readInstant(value.scheduledAt),
        publishedAt = readInstant(value.publishedAt),
    )

    private fun readInstant(value: dynamic): Instant? =
        (value as? Number)?.toLong()?.let(Instant::fromEpochMilliseconds)
}
