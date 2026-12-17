package org.gmautostop.hitchlogmp.data

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.app
import dev.gitlive.firebase.functions.FirebaseFunctions
import dev.gitlive.firebase.functions.functions
import kotlinx.serialization.Serializable
import org.gmautostop.hitchlogmp.FirebasePublicConfig
import org.gmautostop.hitchlogmp.domain.repository.ChronicleShareMode
import org.gmautostop.hitchlogmp.domain.repository.ChronicleShareSettings
import org.gmautostop.hitchlogmp.domain.repository.ChronicleSharingRepository
import org.gmautostop.hitchlogmp.domain.repository.ChronicleViewer
import org.gmautostop.hitchlogmp.domain.repository.SharedChronicle
import org.gmautostop.hitchlogmp.domain.repository.SharedChroniclePage
import org.gmautostop.hitchlogmp.domain.repository.SharedChronicleSummary

@Serializable
private data class SharingRequest(
    val action: String,
    val logId: String? = null,
    val mode: ChronicleShareMode? = null,
    val code: String? = null,
    val viewerUid: String? = null,
    val token: String? = null,
    val after: String? = null,
    val canEdit: Boolean? = null,
)

internal class FirebaseChronicleSharingRepository(
    functions: FirebaseFunctions = Firebase.functions("europe-west1"),
) : ChronicleSharingRepository {
    private val sharing = functions.httpsCallable("chronicleSharing")

    override suspend fun settings(logId: String): ChronicleShareSettings = request(SharingRequest("settings", logId))

    override suspend fun setMode(logId: String, mode: ChronicleShareMode): ChronicleShareSettings =
        request(SharingRequest("setMode", logId, mode = mode))

    override suspend fun findViewer(logId: String, code: String): ChronicleViewer =
        request(SharingRequest("findViewer", logId, code = code))

    override suspend fun addViewer(
        logId: String,
        code: String,
        viewerUid: String,
        canEdit: Boolean,
    ): ChronicleShareSettings =
        request(SharingRequest("addViewer", logId, code = code, viewerUid = viewerUid, canEdit = canEdit))

    override suspend fun removeViewer(logId: String, uid: String): ChronicleShareSettings =
        request(SharingRequest("removeViewer", logId, viewerUid = uid))

    override suspend fun list(after: String?): SharedChroniclePage = request(SharingRequest("list", after = after))

    override suspend fun readForViewer(logId: String): SharedChronicle = request(SharingRequest("read", logId))

    override suspend fun readByLink(token: String): SharedChronicle = request(SharingRequest("read", token = token))

    override suspend fun readLinkSummary(token: String): SharedChronicleSummary =
        request(SharingRequest("summary", token = token))

    override fun linkUrl(token: String): String {
        val host = if (Firebase.app.options.projectId == FirebasePublicConfig.dev.projectId) {
            "hitchlog-test.web.app"
        } else {
            "hitchlog.web.app"
        }
        return "https://$host/c/$token"
    }

    private suspend inline fun <reified T> request(data: SharingRequest): T = sharing(data).data()
}
