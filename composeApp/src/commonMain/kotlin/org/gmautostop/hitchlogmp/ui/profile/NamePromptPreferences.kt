package org.gmautostop.hitchlogmp.ui.profile

import com.russhwolf.settings.Settings

/** «Позже» on the name prompt, remembered per account on this device (not in Firestore). */
interface NamePromptPreferences {
    fun isPostponed(uid: String): Boolean
    fun postpone(uid: String)
}

class SettingsNamePromptPreferences(private val settings: Settings = Settings()) : NamePromptPreferences {

    override fun isPostponed(uid: String): Boolean = settings.getBoolean(key(uid), false)

    override fun postpone(uid: String) {
        settings.putBoolean(key(uid), true)
    }

    private fun key(uid: String) = "$KEY_PREFIX$uid"

    private companion object {
        const val KEY_PREFIX = "profile_name_postponed_"
    }
}
