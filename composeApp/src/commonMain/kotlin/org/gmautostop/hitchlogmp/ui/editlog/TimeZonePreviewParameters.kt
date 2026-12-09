package org.gmautostop.hitchlogmp.ui.editlog

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import kotlinx.datetime.UtcOffset
import org.gmautostop.hitchlogmp.domain.logic.MOSCOW_TIME_ZONE_ID
import org.gmautostop.hitchlogmp.ui.timezone.QuickChoice
import org.gmautostop.hitchlogmp.ui.timezone.QuickChoiceKind
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneMatch
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneOption
import org.gmautostop.hitchlogmp.ui.timezone.groupTimeZoneOptions
import org.gmautostop.hitchlogmp.ui.timezone.quickChoices
import org.gmautostop.hitchlogmp.ui.timezone.searchTimeZones
import kotlin.time.Instant

internal val previewNow = Instant.parse("2026-01-15T06:32:00Z")

/** A clock that doesn't tick: previews show a fixed time. */
internal val previewClock: State<Instant> = mutableStateOf(previewNow)

private fun previewOption(id: String, name: String, hours: Int, minutes: Int = 0) =
    TimeZoneOption(id, name, UtcOffset(hours = hours, minutes = minutes))

private val moscow = previewOption(MOSCOW_TIME_ZONE_ID, "Москва", 3)
private val yekaterinburg = previewOption("Asia/Yekaterinburg", "Екатеринбург", 5)
private val jerusalem = previewOption("Asia/Jerusalem", "Израиль", 2)
private val bermuda = previewOption("Atlantic/Bermuda", "Бермудские Острова", -4)
private val coyhaique = previewOption("America/Coyhaique", "Coyhaique", -3)

/** Already in alphabetical order, as buildTimeZoneOptions returns them; untranslated names last. */
private val previewOptions = listOf(
    bermuda,
    previewOption("Europe/Berlin", "Германия", 1),
    yekaterinburg,
    jerusalem,
    moscow,
    previewOption("America/New_York", "Нью-Йорк", -5),
    previewOption("Asia/Kamchatka", "Петропавловск-Камчатский", 12),
    coyhaique,
)

private fun previewPicker(selected: TimeZoneOption, device: TimeZoneOption, query: String = "") = TimeZonePickerState(
    query = query,
    selectedId = selected.id,
    deviceId = device.id,
    openedAt = previewNow,
    quickChoices = quickChoices(selected = selected, device = device, moscow = moscow),
    groups = groupTimeZoneOptions(previewOptions),
    results = searchTimeZones(previewOptions, query),
    isLoading = false,
)

/** Picker sheet: device zone, device in Moscow, rare zone selected, search, empty search. */
class TimeZonePickerStateProvider : PreviewParameterProvider<TimeZonePickerState> {
    override val values: Sequence<TimeZonePickerState> = sequenceOf(
        previewPicker(selected = yekaterinburg, device = yekaterinburg),
        previewPicker(selected = moscow, device = moscow),
        previewPicker(selected = jerusalem, device = yekaterinburg),
        previewPicker(selected = moscow, device = yekaterinburg, query = "бер"),
        previewPicker(selected = moscow, device = yekaterinburg, query = "Зеленоград"),
    )
}

data class TimeZoneRowPreviewState(val label: String, val isDeviceZone: Boolean, val isActive: Boolean)

/** Row on the edit screen: device zone, another zone, picker open. */
class TimeZoneRowStateProvider : PreviewParameterProvider<TimeZoneRowPreviewState> {
    override val values: Sequence<TimeZoneRowPreviewState> = sequenceOf(
        TimeZoneRowPreviewState("Екатеринбург, UTC+05:00", isDeviceZone = true, isActive = false),
        TimeZoneRowPreviewState("Бермудские Острова, UTC-04:00", isDeviceZone = false, isActive = false),
        TimeZoneRowPreviewState("Москва, UTC+03:00", isDeviceZone = false, isActive = true),
    )
}

/** Search field: empty with the placeholder, with a query. */
class TimeZoneQueryProvider : PreviewParameterProvider<String> {
    override val values: Sequence<String> = sequenceOf("", "бер")
}

data class QuickChoicePreviewState(val choice: QuickChoice, val selected: Boolean)

/** Quick choice rows: rare zone selected, device not selected, Moscow, Moscow on the device. */
class QuickChoiceProvider : PreviewParameterProvider<QuickChoicePreviewState> {
    override val values: Sequence<QuickChoicePreviewState> = sequenceOf(
        QuickChoicePreviewState(QuickChoice(QuickChoiceKind.SELECTED, jerusalem), selected = true),
        QuickChoicePreviewState(QuickChoice(QuickChoiceKind.DEVICE, yekaterinburg), selected = false),
        QuickChoicePreviewState(QuickChoice(QuickChoiceKind.MOSCOW, moscow), selected = false),
        QuickChoicePreviewState(QuickChoice(QuickChoiceKind.MOSCOW_DEVICE, moscow), selected = true),
    )
}

data class ZoneMatchPreviewState(val match: TimeZoneMatch, val selected: Boolean)

/** List rows: plain, selected, name / id / offset highlighted, untranslated name. */
class ZoneMatchProvider : PreviewParameterProvider<ZoneMatchPreviewState> {
    override val values: Sequence<ZoneMatchPreviewState> = sequenceOf(
        ZoneMatchPreviewState(TimeZoneMatch(yekaterinburg), selected = false),
        ZoneMatchPreviewState(TimeZoneMatch(moscow), selected = true),
        ZoneMatchPreviewState(TimeZoneMatch(bermuda, nameMatch = 0 until 3), selected = false),
        ZoneMatchPreviewState(TimeZoneMatch(jerusalem, idMatch = 5 until 8), selected = false),
        ZoneMatchPreviewState(TimeZoneMatch(bermuda, offsetMatch = 3..5), selected = false),
        ZoneMatchPreviewState(TimeZoneMatch(coyhaique), selected = false),
    )
}
