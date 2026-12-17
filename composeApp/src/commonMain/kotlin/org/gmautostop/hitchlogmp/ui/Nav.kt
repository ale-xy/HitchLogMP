package org.gmautostop.hitchlogmp.ui

import kotlinx.serialization.Serializable
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType

sealed interface Screen {

    @Serializable
    data object Auth : Screen

    @Serializable
    data object EmailLogin : Screen

    @Serializable
    data object EmailRegister : Screen

    @Serializable
    data object ForgotPassword : Screen

    @Serializable
    data class ForgotPasswordSent(val email: String) : Screen

    @Serializable
    data object LogList : Screen

    @Serializable
    data object Profile : Screen

    @Serializable
    data object MyRaces : Screen

    @Serializable
    data class Race(val raceId: String) : Screen

    @Serializable
    data object LinkEmail : Screen

    @Serializable
    data class EditLog(val logId: String = "") : Screen

    @Serializable
    data class Log(val logId: String, val sharedEditor: Boolean = false) : Screen

    @Serializable
    data class ShareSettings(val logId: String) : Screen

    @Serializable
    data class SharedChronicle(val logId: String = "", val token: String = "") : Screen

    @Serializable
    data class EditRecord(
        val logId: String,
        val recordId: String = "",
        val recordType: String = HitchLogRecordType.FREE_TEXT.name,
        val sharedEditor: Boolean = false,
    ) : Screen

    @Serializable
    data class RecordHistory(
        val logId: String,
        val recordId: String
    ) : Screen

    @Serializable
    data class LogHistory(val logId: String) : Screen

}


