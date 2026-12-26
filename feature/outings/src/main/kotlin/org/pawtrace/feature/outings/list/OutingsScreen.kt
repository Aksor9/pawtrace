package org.pawtrace.feature.outings.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.QuestionDialog
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.dayText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.feature.outings.OutingsLinks
import org.pawtrace.feature.outings.R
import org.pawtrace.feature.outings.SectionTitle
import kotlin.time.Instant
import org.pawtrace.core.designsystem.R as DesignR

@Composable
fun OutingsRoute(
    links: OutingsLinks,
    modifier: Modifier = Modifier,
    viewModel: OutingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val open by rememberUpdatedState(links.onOpen)
    var isAsking by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { if (it is OutingsUiEffect.ShowSummary) open(it.id) }
    }
    OutingsScreen(state, links, onEnd = { isAsking = true }, modifier)
    if (isAsking) {
        QuestionDialog(
            R.string.outings_end_text,
            R.string.outings_end,
            R.string.outings_end_no,
            onClose = { isAsking = false },
        ) { viewModel.onEvent(OutingsUiEvent.EndConfirmed) }
    }
}

@Composable
internal fun OutingsScreen(
    state: OutingsUiState,
    links: OutingsLinks,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.outings_title))
    Box(Modifier.weight(1f)) {
        when {
            state.isLoading -> SkeletonList()
            state.active == null && state.past.isEmpty() -> NoOutings()
            else -> Outings(state, links, onEnd)
        }
    }
    if (!state.isLoading && state.active == null) {
        ActionButtonLarge(
            stringResource(R.string.outings_new),
            links.onNew,
            Modifier.fillMaxWidth().padding(Spacing.Medium),
            icon = painterResource(DesignR.drawable.ic_add),
        )
    }
}

@Composable
private fun NoOutings() =
    EmptyState(
        stringResource(R.string.outings_none),
        stringResource(R.string.outings_none_text),
        Modifier.verticalScroll(rememberScrollState()),
        icon = painterResource(DesignR.drawable.ic_route),
    )

@Composable
private fun Outings(
    state: OutingsUiState,
    links: OutingsLinks,
    onEnd: () -> Unit,
) = LazyColumn(Modifier.fillMaxWidth()) {
    state.active?.let { item { ActiveOuting(it, state, links, onEnd) } }
    if (state.past.isNotEmpty()) item { SectionTitle(R.string.outings_past) }
    items(state.past, key = { it.outing.id.value }) { PastOuting(it, state.now) { links.onOpen(it.outing.id) } }
}

@Composable
private fun ActiveOuting(
    item: OutingItem,
    state: OutingsUiState,
    links: OutingsLinks,
    onEnd: () -> Unit,
) = Card(
    Modifier.fillMaxWidth().padding(Spacing.Medium),
    colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer),
) {
    Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
        val since = LocalContext.current.momentText(item.outing.startedAt, state.now)
        Text(stringResource(R.string.outings_active), style = MaterialTheme.typography.labelLarge)
        Text(item.outing.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.outings_since, since, durationText(item.durationAt(state.now))))
        if (item.names.isNotEmpty()) Text(item.names.joinToString())
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
            verticalArrangement = Arrangement.spacedBy(Spacing.Small),
        ) {
            LinkButton(stringResource(R.string.outings_map), links.onShowMap)
            LinkButton(stringResource(R.string.outings_progress)) { links.onOpen(item.outing.id) }
        }
        // Next to the button that causes it. Touching that one again is the way to try again.
        state.error?.let { error -> Problem(error) { onEnd() } }
        ActionButtonLarge(stringResource(R.string.outings_end), onEnd, Modifier.fillMaxWidth())
    }
}

@Composable
private fun LinkButton(
    text: String,
    onClick: () -> Unit,
) = OutlinedButton(onClick, Modifier.heightIn(min = TouchTarget.Critical)) {
    Text(text, color = MaterialTheme.colorScheme.onPrimaryContainer)
}

@Composable
private fun PastOuting(
    item: OutingItem,
    now: Instant,
    onClick: () -> Unit,
) = ListItem(
    onClick = onClick,
    supportingContent = {
        val day = LocalContext.current.dayText(item.outing.startedAt)
        val parts = listOf(day, durationText(item.durationAt(now)), item.names.joinToString())
        Text(parts.filter { it.isNotEmpty() }.joinToString(" · "))
    },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(item.outing.name) }
