package org.gmautostop.hitchlogmp.ui.editlog

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.tooling.preview.Preview
import kotlinx.datetime.UtcOffset
import org.gmautostop.hitchlogmp.domain.logic.MOSCOW_TIME_ZONE_ID
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneOption
import org.gmautostop.hitchlogmp.ui.timezone.groupTimeZoneOptions
import org.gmautostop.hitchlogmp.ui.timezone.quickChoices
import org.gmautostop.hitchlogmp.ui.timezone.searchTimeZones
import kotlin.time.Instant

// ── Previews ─────────────────────────────────────────────────────────────────

private val previewNow = Instant.parse("2026-01-15T06:32:00Z")

private fun previewOption(id: String, name: String, hours: Int, minutes: Int = 0) =
    TimeZoneOption(id, name, UtcOffset(hours = hours, minutes = minutes))

private val previewOptions = listOf(
    previewOption(MOSCOW_TIME_ZONE_ID, "Москва", 3),
    previewOption("Europe/Berlin", "Германия", 1),
    previewOption("Asia/Yekaterinburg", "Екатеринбург", 5),
    previewOption("Asia/Jerusalem", "Израиль", 2),
    previewOption("Asia/Kamchatka", "Петропавловск-Камчатский", 12),
    previewOption("Atlantic/Bermuda", "Бермудские Острова", -4),
    previewOption("America/New_York", "Нью-Йорк", -5),
)

private fun previewPicker(selectedId: String, deviceId: String, query: String = "") = TimeZonePickerState(
    query = query,
    selectedId = selectedId,
    deviceId = deviceId,
    openedAt = previewNow,
    quickChoices = quickChoices(
        selected = previewOptions.first { it.id == selectedId },
        device = previewOptions.first { it.id == deviceId },
        moscow = previewOptions.first(),
    ),
    groups = groupTimeZoneOptions(previewOptions),
    results = searchTimeZones(previewOptions, query),
    isLoading = false,
)

@Preview
@Composable
private fun TimeZoneRowPreview() {
    HLTheme {
        Column {
            TimeZoneRow(label = "Екатеринбург, UTC+05:00", isDeviceZone = true, isActive = false, onClick = {})
            TimeZoneRow(label = "Москва, UTC+03:00", isDeviceZone = false, isActive = true, onClick = {})
        }
    }
}

@Preview
@Composable
private fun TimeZonePickerDevicePreview() {
    HLTheme {
        TimeZonePickerContent(previewPicker("Asia/Yekaterinburg", "Asia/Yekaterinburg"), {}, {}, {})
    }
}

@Preview
@Composable
private fun TimeZonePickerDeviceMoscowPreview() {
    HLTheme {
        TimeZonePickerContent(previewPicker(MOSCOW_TIME_ZONE_ID, MOSCOW_TIME_ZONE_ID), {}, {}, {})
    }
}

@Preview
@Composable
private fun TimeZonePickerRarePreview() {
    HLTheme(darkTheme = true) {
        TimeZonePickerContent(previewPicker("Asia/Jerusalem", "Asia/Yekaterinburg"), {}, {}, {})
    }
}

@Preview
@Composable
private fun TimeZonePickerSearchPreview() {
    HLTheme {
        TimeZonePickerContent(previewPicker(MOSCOW_TIME_ZONE_ID, "Asia/Yekaterinburg", query = "бер"), {}, {}, {})
    }
}

@Preview
@Composable
private fun TimeZonePickerEmptyPreview() {
    HLTheme {
        TimeZonePickerContent(previewPicker(MOSCOW_TIME_ZONE_ID, "Asia/Yekaterinburg", query = "Зеленоград"), {}, {}, {})
    }
}
