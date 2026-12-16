package org.gmautostop.hitchlogmp.console.chronicles

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.gmautostop.hitchlogmp.domain.model.race.RACE_TIME_ZONE

data class PublicationTimeForm(
    val date: String,
    val time: String,
    val zone: TimeZone,
)

sealed interface PublicationDialog {
    data class Schedule(val form: PublicationTimeForm) : PublicationDialog
    data class Republish(val participantId: String, val raceNumber: Int?) : PublicationDialog
}

enum class PublicationFailure { LOAD, INVALID_DATE, TOO_EARLY, SAVE, REPUBLISH }

data class ChroniclePublicationUi(
    val publication: ChroniclePublication? = null,
    val dialog: PublicationDialog? = null,
    val busy: Boolean = false,
    val failure: PublicationFailure? = null,
)

class ChroniclePublicationStore(
    private val raceId: String,
    private val gateway: ChroniclePublicationGateway,
    private val scope: CoroutineScope,
) {
    private val ui = MutableStateFlow(ChroniclePublicationUi())
    val state: StateFlow<ChroniclePublicationUi> = ui.asStateFlow()

    suspend fun load() {
        if (ui.value.busy) return
        try {
            val publication = gateway.get(raceId)
            ui.update { it.copy(publication = publication, failure = null) }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            ui.update { it.copy(failure = PublicationFailure.LOAD) }
        }
    }

    fun openSchedule(timeZone: String) {
        val publication = ui.value.publication ?: return
        if (publication.publishedAt != null) return
        val zone = runCatching { TimeZone.of(timeZone) }.getOrElse { TimeZone.of(RACE_TIME_ZONE) }
        val local = publication.scheduledAt?.toLocalDateTime(zone)
        ui.update {
            it.copy(
                dialog = PublicationDialog.Schedule(PublicationTimeForm(
                    date = local?.date?.toString().orEmpty(),
                    time = local?.let(::formatChronicleTime).orEmpty(),
                    zone = zone,
                )),
                failure = null,
            )
        }
    }

    fun openRepublish(participantId: String, raceNumber: Int?) {
        if (ui.value.publication?.publishedAt == null) return
        ui.update { it.copy(dialog = PublicationDialog.Republish(participantId, raceNumber), failure = null) }
    }

    fun changeDate(date: String) = modifySchedule { it.copy(date = date) }
    fun changeTime(time: String) = modifySchedule { it.copy(time = time) }

    private fun modifySchedule(change: (PublicationTimeForm) -> PublicationTimeForm) {
        ui.update { state ->
            val dialog = state.dialog as? PublicationDialog.Schedule ?: return@update state
            if (state.busy) state else state.copy(dialog = dialog.copy(form = change(dialog.form)), failure = null)
        }
    }

    fun close() {
        ui.update { if (it.busy) it else it.copy(dialog = null, failure = null) }
    }

    fun submit() {
        val current = ui.value
        val dialog = current.dialog ?: return
        if (current.busy) return
        val at = (dialog as? PublicationDialog.Schedule)?.form?.let { form ->
            val time = runCatching { LocalDateTime(LocalDate.parse(form.date), LocalTime.parse(form.time)).toInstant(form.zone) }
                .getOrElse {
                    ui.update { it.copy(failure = PublicationFailure.INVALID_DATE) }
                    return
                }
            val minimum = current.publication?.calculatedAt
            // The field presents minutes. Preserve a calculated matching minute with its full precision.
            if (minimum != null && time < minimum && time.toEpochMilliseconds() / 60_000 == minimum.toEpochMilliseconds() / 60_000) {
                minimum
            } else {
                if (minimum != null && time < minimum) {
                    ui.update { it.copy(failure = PublicationFailure.TOO_EARLY) }
                    return
                }
                time
            }
        }
        ui.update { it.copy(busy = true, failure = null) }
        scope.launch {
            try {
                val publication = when (dialog) {
                    is PublicationDialog.Schedule -> gateway.schedule(raceId, checkNotNull(at))
                    is PublicationDialog.Republish -> {
                        gateway.republish(raceId, dialog.participantId)
                        current.publication
                    }
                }
                ui.update { it.copy(publication = publication, dialog = null) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                ui.update {
                    it.copy(failure = when (dialog) {
                        is PublicationDialog.Schedule -> PublicationFailure.SAVE
                        is PublicationDialog.Republish -> PublicationFailure.REPUBLISH
                    })
                }
            } finally {
                ui.update { it.copy(busy = false) }
            }
        }
    }
}
