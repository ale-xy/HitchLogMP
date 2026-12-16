package org.gmautostop.hitchlogmp.console.publicrace

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import org.gmautostop.hitchlogmp.domain.repository.PublishedChronicle
import org.gmautostop.hitchlogmp.domain.repository.PublishedChronicleRepository

sealed interface PublicChronicleRead {
    data object Loading : PublicChronicleRead
    data object Missing : PublicChronicleRead
    data class Found(val chronicle: PublishedChronicle) : PublicChronicleRead
}

class PublicChroniclesStore(private val snapshots: PublishedChronicleRepository) {
    private val selection = MutableStateFlow<String?>(null)
    val selectedId = selection.asStateFlow()

    fun select(participantId: String) { selection.value = participantId }

    fun observeDirectory(raceId: String) = snapshots.observeDirectory(raceId)

    fun observeChronicle(raceId: String, participantId: String) =
        snapshots.observeChronicle(raceId, participantId).map { it?.let(PublicChronicleRead::Found) ?: PublicChronicleRead.Missing }
}
