package org.pawtrace.feature.map

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.ErrorState
import org.pawtrace.core.designsystem.component.SearchBanner
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.component.SubjectRow
import org.pawtrace.core.designsystem.component.SubjectRowState
import org.pawtrace.core.designsystem.component.hasLargeFont
import org.pawtrace.core.designsystem.format.arrowDeg
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.search.SearchRequest
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.Heading

/**
 * The list of animals (RF-MAP-06). Collapsed, only its first part is visible: the animal in the worst state.
 *
 * @param onPeekHeight height in pixels of what is visible when it is collapsed.
 */
@Composable
internal fun SubjectSheet(
    state: MapUiState,
    heading: () -> Heading?,
    isExpanded: Boolean,
    maxListHeight: Dp,
    actions: MapActions,
    onPeekHeight: (Int) -> Unit,
) {
    val onEvent = actions.onEvent
    val peek = Modifier.fillMaxWidth().onSizeChanged { if (!isExpanded) onPeekHeight(it.height) }
    when (val subjects = state.subjects) {
        is SubjectsState.Loading -> {
            SkeletonList(peek, rows = 1)
        }

        is SubjectsState.Failed -> {
            ErrorState(subjects.error, { onEvent(MapUiEvent.RetryClicked) }, peek)
        }

        is SubjectsState.Ready -> {
            val worst = subjects.worst
            if (worst == null) {
                EmptyState(stringResource(R.string.empty_title), stringResource(R.string.empty_text), peek) {
                    ActionButtonLarge(stringResource(R.string.empty_add), actions.onAddSubject)
                }
            } else {
                Box(peek) {
                    if (isExpanded) {
                        SortChips(
                            state.choices.sort,
                            onEvent,
                        )
                    } else {
                        // With a large font, the banner would cover the map. It is in the list.
                        ItemRow(worst, state.units, heading, onEvent, showsBanner = !hasLargeFont)
                    }
                }
                LazyColumn(Modifier.heightIn(max = maxListHeight)) {
                    items(subjects.items, key = { it.id.value }) { ItemRow(it, state.units, heading, onEvent) }
                }
            }
        }
    }
}

@Composable
private fun SortChips(
    chosen: SubjectSort,
    onEvent: (MapUiEvent) -> Unit,
) {
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .selectableGroup()
            .padding(horizontal = Spacing.Medium),
        Arrangement.spacedBy(Spacing.Small),
    ) {
        SubjectSort.entries.forEach { sort ->
            FilterChip(
                selected = sort == chosen,
                onClick = { onEvent(MapUiEvent.SortChosen(sort)) },
                label = { Text(stringResource(sort.text)) },
                modifier = Modifier.heightIn(min = TouchTarget.Minimum),
            )
        }
    }
}

private val SubjectSort.text: Int
    get() =
        when (this) {
            SubjectSort.NEAREST -> R.string.sort_nearest
            SubjectSort.OLDEST -> R.string.sort_oldest
            SubjectSort.NAME -> R.string.sort_name
        }

@Composable
private fun ItemRow(
    item: SubjectItem,
    units: Units,
    heading: () -> Heading?,
    onEvent: (MapUiEvent) -> Unit,
    showsBanner: Boolean = true,
) = Column {
    val row = item.toRowState(units, heading())
    val isSearched = item.status.searchLeft != null && showsBanner
    SubjectRow(
        state = if (isSearched) row.copy(intervals = null) else row,
        onClick = { onEvent(MapUiEvent.SubjectClicked(item.id)) },
        icon = SubjectIcons.painter(item.status.subject.iconKey),
    )
    if (isSearched) {
        SearchBanner(
            item.status,
            onStop = { onEvent(MapUiEvent.SearchRequested(SearchRequest.Stop(item.id))) },
            Modifier.padding(start = Spacing.Medium, end = Spacing.Medium, bottom = Spacing.Small),
        )
    }
}

@Composable
internal fun SubjectItem.toRowState(
    units: Units,
    heading: Heading?,
) = SubjectRowState(
    name = status.subject.name,
    color = status.subject.color.toColor(),
    freshness = status.freshness,
    age = status.position?.age,
    distance = distanceM?.let { distanceText(it, units) },
    bearingDeg = arrowDeg(bearingDeg, heading),
    batteryPct = status.battery?.percent,
    isBatteryLow = status.battery?.isLow == true,
    photoUri = status.subject.photoUri,
    isTrackerSuspect = status.isTrackerSuspect,
    intervals = status.intervals,
    note = coveredM?.let { stringResource(R.string.covered, distanceText(it, units)) },
)

internal fun org.pawtrace.core.model.ColorArgb.toColor() = Color(value)
