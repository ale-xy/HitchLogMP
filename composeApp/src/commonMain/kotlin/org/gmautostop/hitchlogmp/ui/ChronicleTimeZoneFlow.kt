package org.gmautostop.hitchlogmp.ui

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.datetime.TimeZone
import org.gmautostop.hitchlogmp.domain.logic.chronicleTimeZone
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response

/**
 * The chronicle's time zone for screens that show moments (e.g. edit times) of the chronicle.
 * If the chronicle can't be loaded, falls back to the device zone: those screens report their
 * own loading errors, and the zone only affects how times are shown.
 */
fun Repository.chronicleTimeZone(logId: String): Flow<TimeZone> =
    getLog(logId)
        .mapNotNull { response ->
            when (response) {
                is Response.Success -> response.data.chronicleTimeZone
                is Response.Failure -> TimeZone.currentSystemDefault()
                is Response.Loading -> null
            }
        }
        .distinctUntilChanged()
