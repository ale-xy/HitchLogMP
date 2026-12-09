package org.gmautostop.hitchlogmp.domain.model

import kotlinx.datetime.LocalDateTime

data class HitchLogRecord(
    val id: String = "",
    /** Wall-clock time in the chronicle's time zone (see chronicleTimeZone). */
    val time: LocalDateTime,
    val type: HitchLogRecordType = HitchLogRecordType.FREE_TEXT,
    val text: String = "",
    val deleted: Boolean = false,
    val edited: Boolean = false
)
