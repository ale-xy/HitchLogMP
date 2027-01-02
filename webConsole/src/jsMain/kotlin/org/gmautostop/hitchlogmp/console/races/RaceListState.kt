package org.gmautostop.hitchlogmp.console.races

import org.gmautostop.hitchlogmp.domain.logic.effectiveStatus
import org.gmautostop.hitchlogmp.domain.logic.zone
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.time.Instant

/** Filter chips of the race list (design: Main — Все / Активные / Архив; phone: Активные / Архив). */
enum class RaceFilter { ALL, ACTIVE, ARCHIVE }

/** One race in the list. Ready for display apart from the texts (Strings). */
data class RaceListItem(
    val id: String,
    val number: Int?,
    val name: String,
    /** Start in the race's zone, `dd.MM.yyyy HH:mm`; null — not set yet. */
    val start: String?,
    /** Start date only (phone card), `dd.MM.yyyy`; null — not set yet. */
    val startDate: String?,
    val phase: RacePhase,
    /** Public names of the race's arbiters, in the order they were added. */
    val arbiters: List<String>,
) {
    /** «Архив» = closed races; everything else is active. */
    val archived: Boolean get() = phase in setOf(RacePhase.CLOSED, RacePhase.CANCELLING, RacePhase.CANCELLED)
}

sealed interface RaceListState {
    data object Loading : RaceListState

    /** [items] may be empty: «Гонок пока нет» (design: RacesEmpty). */
    data class Loaded(val items: List<RaceListItem>) : RaceListState

    data class Error(val error: ConsoleError) : RaceListState
}

fun Response<List<Race>>.toRaceListState(now: Instant): RaceListState = when (this) {
    is Response.Loading -> RaceListState.Loading
    is Response.Failure -> RaceListState.Error(error.toConsoleError())
    is Response.Success -> RaceListState.Loaded(data.map { it.toRaceListItem(now) })
}

fun Race.toRaceListItem(now: Instant): RaceListItem {
    val zone = zone()
    return RaceListItem(
        id = id,
        number = displayNumber,
        name = name.trim(),
        start = startAt?.formatDateTime(zone),
        startDate = startAt?.formatDate(zone),
        phase = effectiveStatus(this, now),
        arbiters = arbiters.mapNotNull { uid -> arbiterInfo[uid]?.name?.trim()?.takeIf { it.isNotEmpty() } },
    )
}

fun List<RaceListItem>.filteredBy(filter: RaceFilter): List<RaceListItem> = when (filter) {
    RaceFilter.ALL -> this
    RaceFilter.ACTIVE -> filterNot { it.archived }
    RaceFilter.ARCHIVE -> filter { it.archived }
}
