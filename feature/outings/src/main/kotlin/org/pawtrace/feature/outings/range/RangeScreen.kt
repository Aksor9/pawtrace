package org.pawtrace.feature.outings.range

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.OneOf
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.dayText
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.range.RangeTest
import org.pawtrace.core.mapui.content.MapContent
import org.pawtrace.core.mapui.content.RouteCursor
import org.pawtrace.core.mapui.content.SignalDot
import org.pawtrace.core.model.OutingId
import org.pawtrace.feature.outings.R
import org.pawtrace.feature.outings.route.MapAndDetails
import org.pawtrace.feature.outings.route.RouteMap
import org.pawtrace.feature.outings.walk.Headline

/** @param outing `null` for the last one. */
@Composable
fun RangeRoute(
    outing: OutingId?,
    onNewOuting: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RangeViewModel = hiltViewModel<RangeViewModel, RangeViewModel.Factory> { it.create(outing?.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RangeScreen(state, onNewOuting, onBack, modifier)
}

@Composable
internal fun RangeScreen(
    state: RangeUiState,
    onNewOuting: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.range_title), onBack = onBack)
    when (state) {
        RangeUiState.Loading -> {
            SkeletonList()
        }

        RangeUiState.Empty -> {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(Spacing.Medium),
                Arrangement.spacedBy(Spacing.Medium),
            ) {
                Text(stringResource(R.string.range_empty))
                HowTo()
                ActionButtonLarge(stringResource(R.string.outings_new), onNewOuting, Modifier.fillMaxWidth())
            }
        }

        is RangeUiState.Content -> {
            Content(state)
        }
    }
}

@Composable
private fun Content(state: RangeUiState.Content) {
    // The first one stays, although in an active outing the app hears another one more times later.
    val first =
        state.animals
            .firstOrNull()
            ?.subject
            ?.id
            ?.value
    var chosen by rememberSaveable { mutableStateOf(first) }
    val byName = remember(state.animals) { state.animals.sortedBy { it.subject.name } }
    val animal = state.animals.find { it.subject.id.value == chosen } ?: state.animals.firstOrNull()
    var place by rememberSaveable(animal?.subject?.id?.value) { mutableStateOf<RangePlace?>(null) }
    val test = animal?.test ?: RangeTest()
    val shown = place ?: remember(test) { RangePlace.mostUseful(test) }
    val color = animal?.run { Color(subject.color.value) } ?: MaterialTheme.colorScheme.outline
    val map: @Composable (Modifier) -> Unit = { Places(state, animal, shown, color, it) }
    MapAndDetails(map.takeIf { test.heard.isNotEmpty() }) {
        val day = LocalContext.current.dayText(state.outing.startedAt)
        // Without a name of its own, an outing has that of its day.
        val name = state.outing.name
        Text(
            if (name == day) day else stringResource(R.string.range_outing, name, day),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.animals.size > 1) {
            OneOf(byName, animal, { it?.subject?.name.orEmpty() }) { chosen = it?.subject?.id?.value }
        }
        val farthest = test.farthest
        val charts = animal?.charts
        if (farthest == null || charts == null) {
            Text(stringResource(R.string.range_none))
        } else {
            val distance = distanceText(farthest.distanceM, state.units)
            Headline(
                stringResource(R.string.range_farthest),
                stringResource(R.string.range_farthest_value, distance, farthest.rssi),
            )
            Legend(shown, color) { place = it }
            Charts(charts, color, state.units)
            Bands(charts.bands, state.units)
        }
        Notes(test)
        HowTo()
    }
}

/** The one that was farthest has a ring, to find it. */
@Composable
private fun Places(
    state: RangeUiState.Content,
    animal: RangeOf?,
    place: RangePlace,
    color: Color,
    modifier: Modifier,
) {
    val test = animal?.test ?: return
    val over =
        remember(test, place, color) {
            MapContent(
                dots = test.heard.map { SignalDot(color, place.of(it), it.level) },
                cursor = test.farthest?.let { RouteCursor(color, place.of(it)) },
            )
        }
    val description = stringResource(R.string.range_map, animal.subject.name)
    RouteMap(emptyList(), emptyList(), state.regions, state.units, modifier, over, description)
}

/** What is not in the charts. */
@Composable
private fun Notes(test: RangeTest) {
    val notes =
        listOfNotNull(
            test.repeated.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.range_repeated, it, it) },
            test.unknown.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.range_unknown, it, it) },
            stringResource(R.string.range_lost),
        )
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        notes.forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun HowTo() =
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        Text(
            stringResource(R.string.range_how),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        listOf(
            R.string.range_how_start,
            R.string.range_how_collar,
            R.string.range_how_walk,
            R.string.range_how_wait,
        ).forEach { Text(stringResource(it)) }
    }
