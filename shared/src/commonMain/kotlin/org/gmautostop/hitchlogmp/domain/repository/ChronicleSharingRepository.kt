package org.gmautostop.hitchlogmp.domain.repository

import kotlinx.serialization.Serializable
import org.gmautostop.hitchlogmp.domain.model.CheckpointMark
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.domain.model.race.displayNumberFromName

@Serializable
enum class ChronicleShareMode { PRIVATE, USERS, LINK }

@Serializable
data class ChronicleViewer(val uid: String, val displayName: String, val canEdit: Boolean = false)

@Serializable
data class ChronicleShareSettings(
    val name: String,
    val isRace: Boolean,
    val canShare: Boolean,
    val mode: ChronicleShareMode,
    val viewers: List<ChronicleViewer>,
    val linkToken: String?,
)

@Serializable
data class SharedChronicleSummary(
    val logId: String = "",
    val name: String,
    val ownerName: String,
    val creationTime: Long?,
    val isRace: Boolean,
    val raceName: String = "",
    val canEdit: Boolean = false,
) {
    val raceNumber: Int? get() = displayNumberFromName(raceName)
}

@Serializable
data class SharedChroniclePage(val items: List<SharedChronicleSummary>, val nextCursor: String?)

@Serializable
data class SharedChronicleRecord(
    val timestamp: Long,
    val type: HitchLogRecordType,
    val text: String,
    val meetNumber: String? = null,
    val meetRawNumber: String? = null,
    val meetNames: String? = null,
    val checkpointCode: String? = null,
    val checkpointDescription: String? = null,
    val finishCondition: String? = null,
    val marks: List<CheckpointMark> = emptyList(),
)

@Serializable
data class SharedChronicle(
    val name: String,
    val ownerName: String,
    val creationTime: Long?,
    val isRace: Boolean,
    val timeZone: String?,
    val records: List<SharedChronicleRecord>,
)

interface ChronicleSharingRepository {
    suspend fun settings(logId: String): ChronicleShareSettings
    suspend fun setMode(logId: String, mode: ChronicleShareMode): ChronicleShareSettings
    suspend fun findViewer(logId: String, code: String): ChronicleViewer
    suspend fun addViewer(logId: String, code: String, viewerUid: String, canEdit: Boolean): ChronicleShareSettings
    suspend fun removeViewer(logId: String, uid: String): ChronicleShareSettings
    suspend fun list(after: String? = null): SharedChroniclePage
    suspend fun readForViewer(logId: String): SharedChronicle
    suspend fun readByLink(token: String): SharedChronicle
    suspend fun readLinkSummary(token: String): SharedChronicleSummary
    fun linkUrl(token: String): String
}

private val shareLinkTokenFormat = Regex("[A-Za-z0-9_-]{43}")

fun parseSharedChroniclePath(path: String): String? =
    path.takeIf { it.startsWith("/c/") }?.removePrefix("/c/")
        ?.takeIf(shareLinkTokenFormat::matches)
