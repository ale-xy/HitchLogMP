package org.gmautostop.hitchlogmp.ui.history

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.style.TextDecoration
import hitchlogmp.composeapp.generated.resources.*
import kotlinx.coroutines.flow.*
import org.gmautostop.hitchlogmp.dateFormat
import org.gmautostop.hitchlogmp.domain.model.CheckpointMark
import org.gmautostop.hitchlogmp.domain.model.RecordFields
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.timeFormat
import org.gmautostop.hitchlogmp.ui.designsystem.tokens.HLTypography
import org.gmautostop.hitchlogmp.ui.recordedit.markRestSummary
import org.jetbrains.compose.resources.stringResource

internal val LocalHistoryNumbers = compositionLocalOf<Map<String, String>> { emptyMap() }

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal fun Repository.historyNumbers(logId: String, races: RaceRepository) =
    getLog(logId).map { (it as? Response.Success)?.data?.raceId }
        .distinctUntilChanged()
        .flatMapLatest { raceId ->
            if (raceId.isNullOrBlank()) flowOf(emptyMap())
            else races.observePublicParticipants(raceId).map { response ->
                (response as? Response.Success)?.data.orEmpty().mapNotNull { crew ->
                    crew.raceNumber?.let { crew.id to it.toString() }
                }.toMap()
            }
        }

@Composable
internal fun MarksHeading() {
    Text(
        text = stringResource(Res.string.record_marks).uppercase(),
        style = HLTypography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun MarkChanges(before: RecordFields?, after: RecordFields?) {
    val old = before?.marks.orEmpty()
    val new = after?.marks.orEmpty()
    if (old == new) return
    Column {
        MarksHeading()
        repeat(maxOf(old.size, new.size)) { index ->
            val previous = old.getOrNull(index)
            val current = new.getOrNull(index)
            if (previous != current) {
                previous?.let { MarkLine(index, it, removed = true) }
                current?.let { MarkLine(index, it, removed = false) }
            }
        }
    }
}

@Composable
internal fun MarkLine(index: Int, mark: CheckpointMark, removed: Boolean) {
    val numbers = LocalHistoryNumbers.current
    val number = mark.rawNumber ?: mark.participantId?.let(numbers::get)
    val details = listOfNotNull(
        number?.let { stringResource(Res.string.record_crew_number, it) }
            ?: mark.participantId?.let { stringResource(Res.string.record_crew_number, "?") },
        mark.date?.let { dateFormat.format(it) },
        mark.time?.let { timeFormat.format(it) },
        markRestSummary(mark),
    ).joinToString(" · ")
    Text(
        text = "${index + 1}. $details",
        style = MaterialTheme.typography.bodyMedium,
        color = if (removed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        textDecoration = if (removed) TextDecoration.LineThrough else null,
    )
}
