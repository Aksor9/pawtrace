package org.pawtrace.feature.outings.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.OneOf
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.QuestionDialog
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.dayText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.outing.OutingSummary
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.feature.outings.R
import org.pawtrace.feature.outings.SectionTitle
import org.pawtrace.feature.outings.SummaryLinks
import org.pawtrace.feature.outings.route.MapAndDetails
import org.pawtrace.feature.outings.route.RouteMap
import org.pawtrace.feature.outings.route.rememberRouteLines
import kotlin.time.Duration
import kotlin.time.Instant

@Composable
fun SummaryRoute(
    id: OutingId,
    links: SummaryLinks,
    modifier: Modifier = Modifier,
    viewModel: SummaryViewModel = hiltViewModel<SummaryViewModel, SummaryViewModel.Factory> { it.create(id.value) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(links.onClose)
    var isAsking by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel) { viewModel.effects.collect { close() } }
    SummaryScreen(state, links, onDelete = { isAsking = true }, modifier)
    if (isAsking) {
        QuestionDialog(
            R.string.summary_delete_text,
            R.string.summary_delete,
            R.string.summary_keep,
            onClose = { isAsking = false },
        ) { viewModel.onEvent(SummaryUiEvent.DeleteConfirmed) }
    }
}

@Composable
internal fun SummaryScreen(
    state: SummaryUiState,
    links: SummaryLinks,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    val content = state as? SummaryUiState.Content
    TitleBar(content?.summary?.outing?.name ?: stringResource(R.string.summary_title), onBack = links.onClose)
    if (content == null) SkeletonList() else Content(content, links, onDelete)
}

@Composable
private fun Content(
    state: SummaryUiState.Content,
    links: SummaryLinks,
    onDelete: () -> Unit,
) = MapAndDetails(map = if (state.summary.hasMap) ({ Routes(state, it) }) else null) {
    val summary = state.summary
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
        Text(durationText(state.duration), style = MaterialTheme.typography.headlineMedium)
        Text(summary.outing.periodText())
        summary.outing.cutText(state.now)?.let { Text(it) }
        if (summary.outing.notes.isNotBlank()) Text(summary.outing.notes)
    }
    if (summary.outing.isActive) Notice(stringResource(R.string.summary_active))
    if (summary.interruption > Duration.ZERO) {
        Notice(stringResource(R.string.summary_interruption, durationText(summary.interruption)))
    }
    if (summary.hasMap) {
        SecondaryActionLarge(
            stringResource(R.string.replay_title),
            links.onReplay,
            Modifier.fillMaxWidth(),
            painterResource(R.drawable.ic_play),
        )
    }
    Figures(state, links)
    if (summary.animals.any { it.stats?.quality?.interval != null }) {
        Text(
            stringResource(R.string.summary_minimum),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Alerts(summary.alerts, state)
    SecondaryActionLarge(stringResource(R.string.summary_edit), links.onEdit, Modifier.fillMaxWidth())
    if (summary.animals.any { it.stats?.quality?.fixes != 0 }) {
        SecondaryActionLarge(stringResource(R.string.summary_export), links.onExport, Modifier.fillMaxWidth())
    }
    if (summary.outing.subjects.isNotEmpty()) {
        SecondaryActionLarge(stringResource(R.string.range_open), links.onRange, Modifier.fillMaxWidth())
    }
    if (summary.hasMap) {
        SecondaryActionLarge(stringResource(R.string.summary_share), links.onShare, Modifier.fillMaxWidth())
    }
    state.error?.let { error -> Problem(error) { onDelete() } }
    // Until it ends, the way out is to end it.
    if (!summary.outing.isActive) {
        TextButton(onDelete, Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical)) {
            Text(stringResource(R.string.summary_delete), color = MaterialTheme.colorScheme.error)
        }
    }
}

/** Without it there is nothing to draw. */
internal val OutingSummary.hasMap: Boolean get() = (animals.map { it.stats } + user).any { it.hasWay }

@Composable
private fun Routes(
    state: SummaryUiState.Content,
    modifier: Modifier,
) {
    val lines = rememberRouteLines(state.map.routes, state.summary.animals.map { it.subject })
    val names = lines.mapNotNull { it.name }.distinct().reversed()
    RouteMap(lines, names, state.map.regions, state.units, modifier)
}

/** What each one did, one by one or side by side. */
@Composable
private fun Figures(
    state: SummaryUiState.Content,
    links: SummaryLinks,
) {
    val summary = state.summary
    val compared = summary.compared()
    var isTable by rememberSaveable { mutableStateOf(false) }
    if (compared.size > 1) {
        val label = @Composable { table: Boolean ->
            stringResource(if (table) R.string.compare_table else R.string.compare_cards)
        }
        OneOf(listOf(false, true), isTable, label) { isTable = it }
    }
    if (isTable && compared.size > 1) {
        Comparison(compared, state.units)
    } else {
        summary.animals.forEach { AnimalCard(it, state.units) { links.onWalk(it.subject.id) } }
        UserCard(summary.user, state.units) { links.onWalk(null) }
    }
}

/** `null` if all of it counts. */
@Composable
private fun Outing.cutText(now: Instant): String? {
    if (cut.from == null && cut.until == null) return null
    val period = periodAt(now)
    val context = LocalContext.current
    val from = context.momentText(period.start, startedAt)
    return stringResource(R.string.summary_cut, from, context.momentText(period.endInclusive, startedAt))
}

/** The day, with the times. The end has its day too if it is another one. */
@Composable
private fun Outing.periodText(): String {
    val context = LocalContext.current
    val day = context.dayText(startedAt)
    val start = context.momentText(startedAt, startedAt)
    val end = endedAt ?: return stringResource(R.string.summary_since, day, start)
    return stringResource(R.string.summary_period, day, start, context.momentText(end, startedAt))
}
