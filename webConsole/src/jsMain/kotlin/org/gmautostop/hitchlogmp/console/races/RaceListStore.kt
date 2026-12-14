package org.gmautostop.hitchlogmp.console.races

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.domain.model.race.RACE_TIME_ZONE
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceKind
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.time.Instant

sealed interface NewRaceError {
    /** Number is not a positive whole number. */
    data object InvalidNumber : NewRaceError

    /** Neither number nor name: the race would have no title. */
    data object NumberOrNameRequired : NewRaceError

    /** Date is not `дд.мм.гггг`. */
    data object InvalidDate : NewRaceError

    data class Failed(val error: ConsoleError) : NewRaceError
}

/** «Новая гонка» dialog (design: NewRace, phone: m-NewRace). Fields are kept as typed. */
data class NewRaceForm(
    val number: String = "",
    val name: String = "",
    val kind: RaceKind = RaceKind.PAIR,
    val date: String = "",
    val inProgress: Boolean = false,
    val error: NewRaceError? = null,
)

/** Validates the form; the race or the first error. A date gives the start at 00:00 of that day in Moscow. */
fun NewRaceForm.toRace(): Result<Race> {
    val numberText = number.trim()
    val parsedNumber = if (numberText.isEmpty()) null else numberText.toIntOrNull()?.takeIf { it > 0 }
    if (numberText.isNotEmpty() && parsedNumber == null) return Result.failure(NewRaceException(NewRaceError.InvalidNumber))
    val trimmedName = name.trim()
    if (parsedNumber == null && trimmedName.isEmpty()) {
        return Result.failure(NewRaceException(NewRaceError.NumberOrNameRequired))
    }
    val dateText = date.trim()
    val parsedDate = if (dateText.isEmpty()) null else parseDate(dateText)
    if (dateText.isNotEmpty() && parsedDate == null) return Result.failure(NewRaceException(NewRaceError.InvalidDate))
    return Result.success(
        Race(
            number = parsedNumber,
            name = trimmedName,
            kind = kind,
            timeZone = RACE_TIME_ZONE,
            startAt = parsedDate?.startOfDay(TimeZone.of(RACE_TIME_ZONE)),
        )
    )
}

class NewRaceException(val error: NewRaceError) : Exception(error.toString())

/**
 * Race list (design: Main / RacesEmpty, phone: m-Races / m-RacesEmpty) and the «Новая гонка» dialog.
 * The list flow is cold: collected while the screen is shown.
 */
class RaceListStore(
    private val raceRepository: RaceRepository,
    private val scope: CoroutineScope,
    private val navigate: (ConsoleRoute) -> Unit,
    private val now: () -> Flow<Instant> = { minuteTicker() },
) {
    val filter: StateFlow<RaceFilter>
        field = MutableStateFlow(RaceFilter.ALL)

    /** Null — the dialog is closed. */
    val newRace: StateFlow<NewRaceForm?>
        field = MutableStateFlow<NewRaceForm?>(null)

    fun observe(): Flow<RaceListState> =
        combine(raceRepository.observeManagedRaces(), now()) { races, time -> races.toRaceListState(time) }

    fun setFilter(value: RaceFilter) {
        filter.value = value
    }

    fun openNewRace() {
        newRace.value = NewRaceForm()
    }

    fun closeNewRace() {
        if (newRace.value?.inProgress == true) return
        newRace.value = null
    }

    fun onNumberChange(value: String) = editForm { it.copy(number = value, error = null) }
    fun onNameChange(value: String) = editForm { it.copy(name = value, error = null) }
    fun onKindChange(value: RaceKind) = editForm { it.copy(kind = value, error = null) }
    fun onDateChange(value: String) = editForm { it.copy(date = value, error = null) }

    /** Creates the draft and opens its settings. */
    fun create() {
        val form = newRace.value ?: return
        if (form.inProgress) return
        val race = form.toRace().getOrElse { error ->
            newRace.value = form.copy(error = (error as NewRaceException).error)
            return
        }
        newRace.value = form.copy(inProgress = true, error = null)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = try {
                raceRepository.createRace(race).awaitResult()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                console.error("Unexpected error creating a race", error)
                newRace.update { it?.copy(error = NewRaceError.Failed(ConsoleError.Unexpected)) }
                return@launch
            } finally {
                newRace.update { it?.copy(inProgress = false) }
            }
            when (result) {
                is Response.Success -> {
                    newRace.value = null
                    navigate(ConsoleRoute.RaceSettings(result.data))
                }
                is Response.Failure -> newRace.update {
                    it?.copy(error = NewRaceError.Failed(result.error.toConsoleError()))
                }
                is Response.Loading -> Unit
            }
        }
    }

    private fun editForm(change: (NewRaceForm) -> NewRaceForm) {
        newRace.update { form -> form?.takeUnless { it.inProgress }?.let(change) ?: form }
    }
}
