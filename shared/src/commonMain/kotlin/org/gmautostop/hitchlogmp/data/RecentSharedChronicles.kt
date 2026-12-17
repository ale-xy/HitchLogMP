package org.gmautostop.hitchlogmp.data

import com.russhwolf.settings.Settings
import org.gmautostop.hitchlogmp.domain.repository.parseSharedChroniclePath

/** Recently opened links on this device. Named shares always come from the server. */
class RecentSharedChronicles(private val settings: Settings = Settings()) {
    fun load(uid: String): List<String> = settings.getStringOrNull(key(uid)).orEmpty()
        .lineSequence()
        .mapNotNull { parseSharedChroniclePath("/c/$it") }
        .distinct()
        .take(MAX_RECENT_LINKS)
        .toList()

    fun remember(uid: String, token: String) {
        if (parseSharedChroniclePath("/c/$token") == null) return
        val tokens = (listOf(token) + load(uid)).distinct().take(MAX_RECENT_LINKS)
        settings.putString(key(uid), tokens.joinToString("\n"))
    }

    private fun key(uid: String) = "recent_shared_chronicles_$uid"

    private companion object {
        const val MAX_RECENT_LINKS = 10
    }
}
