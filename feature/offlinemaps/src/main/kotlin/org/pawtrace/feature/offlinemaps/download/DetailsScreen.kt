package org.pawtrace.feature.offlinemaps.download

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.component.Warning
import org.pawtrace.core.designsystem.component.WholeNumberSlider
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.format.sizeText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.map.MapPlan
import org.pawtrace.core.model.MapSource
import org.pawtrace.feature.offlinemaps.Progress
import org.pawtrace.feature.offlinemaps.R
import org.pawtrace.feature.offlinemaps.label
import org.pawtrace.core.designsystem.R as DesignR

/** The second step of a download: what, and how much it takes. */
@Composable
internal fun DetailsScreen(
    details: DownloadDetails,
    error: AppError?,
    actions: DetailsActions,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.download_details_title), onBack = actions.onBack)
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(Spacing.Medium),
        Arrangement.spacedBy(Spacing.Small),
    ) {
        error?.let { Warning(stringResource(it.message)) }
        OutlinedTextField(
            details.name,
            { actions.onEvent(DownloadMapUiEvent.NameChanged(it)) },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.maps_name)) },
            singleLine = true,
        )
        Heading(R.string.download_sources)
        details.sources.forEach { SourceRow(it, actions) }
        TextButton(actions.onAddSource, Modifier.heightIn(min = TouchTarget.Minimum)) {
            Text(stringResource(R.string.download_add_source))
        }
        Heading(R.string.download_detail)
        DetailChoice(details, actions.onEvent)
        EstimateText(details.estimate, actions)
        ActionButtonLarge(
            stringResource(R.string.download_start),
            { actions.onEvent(DownloadMapUiEvent.DownloadClicked) },
            Modifier.fillMaxWidth(),
            icon = painterResource(DesignR.drawable.ic_download),
            enabled = details.canDownload,
        )
    }
}

@Composable
private fun Heading(
    @StringRes text: Int,
) = Text(
    stringResource(text),
    Modifier.padding(top = Spacing.Small).semantics { heading() },
    style = MaterialTheme.typography.titleMedium,
)

@Composable
private fun SourceRow(
    choice: SourceChoice,
    actions: DetailsActions,
) = Column {
    val source = choice.source
    val name = source.nameIn(LocalConfiguration.current.locales[0].language)
    val isAllowed = source.policy.offlineAllowed
    val toggle = {
        if (choice.needsKey && !choice.isChosen) {
            actions.openDialog(SourceDialog.WriteKey(source.id, name))
        } else {
            actions.onEvent(DownloadMapUiEvent.SourceToggled(source.id))
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget.Critical)
            .toggleable(choice.isChosen, isAllowed, Role.Checkbox) { toggle() },
        Arrangement.spacedBy(Spacing.Medium),
        Alignment.CenterVertically,
    ) {
        Checkbox(choice.isChosen, onCheckedChange = null, enabled = isAllowed)
        Column {
            Text(name)
            Text(
                if (isAllowed) thanksText(source) else stringResource(R.string.download_not_allowed),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    FlowRow {
        if (source.policy.requiresApiKey) {
            val text = if (choice.needsKey) R.string.download_key_write else R.string.download_key_change
            SmallAction(text) { actions.openDialog(SourceDialog.WriteKey(source.id, name)) }
        }
        if (choice.isOwn) {
            SmallAction(R.string.download_source_remove) { actions.openDialog(SourceDialog.Remove(source.id, name)) }
        }
    }
}

/** What it is, whose it is and with what license. */
@Composable
private fun thanksText(source: MapSource): String =
    listOf(stringResource(source.kind.label), source.attribution, source.license)
        .filter(String::isNotBlank)
        .joinToString(" · ")

@Composable
private fun SmallAction(
    @StringRes text: Int,
    onClick: () -> Unit,
) = TextButton(onClick, Modifier.heightIn(min = TouchTarget.Minimum)) { Text(stringResource(text)) }

@Composable
private fun DetailChoice(
    details: DownloadDetails,
    onEvent: (DownloadMapUiEvent) -> Unit,
) {
    val text = stringResource(R.string.download_level, details.maxZoom, stringResource(contentAt(details.maxZoom)))
    Text(text)
    WholeNumberSlider(
        value = details.maxZoom,
        range = details.zooms,
        name = stringResource(R.string.download_detail),
        text = text,
        onChange = { onEvent(DownloadMapUiEvent.ZoomChosen(it)) },
    )
}

/** What the most detailed tiles of a base map show. */
@StringRes
private fun contentAt(maxZoom: Int): Int =
    when {
        maxZoom >= PATHS_ZOOM -> R.string.download_level_paths
        maxZoom >= TRACKS_ZOOM -> R.string.download_level_tracks
        maxZoom >= VILLAGES_ZOOM -> R.string.download_level_villages
        else -> R.string.download_level_towns
    }

@Composable
private fun EstimateText(
    estimate: Estimate,
    actions: DetailsActions,
) = when (estimate) {
    is Estimate.Nothing -> {
        Text(stringResource(R.string.download_nothing_chosen))
    }

    is Estimate.Measuring -> {
        Text(stringResource(R.string.download_measuring))
        Progress(fraction = null)
    }

    is Estimate.Ready -> {
        PlanText(estimate.plan, actions)
    }

    is Estimate.Failed -> {
        // Only the area can solve it if there is nothing there.
        if (estimate.error == AppError.MapAreaEmpty) {
            Warning(
                stringResource(estimate.error.message),
                stringResource(R.string.download_other_area),
                actions.onBack,
            )
        } else {
            Warning(stringResource(estimate.error.message), stringResource(DesignR.string.action_retry)) {
                actions.onEvent(DownloadMapUiEvent.RetryClicked)
            }
        }
    }
}

/** The size or, if it is over some limit, the way to be under it (SDD §12.5). */
@Composable
private fun PlanText(
    plan: MapPlan,
    actions: DetailsActions,
) {
    val bytes = plan.bytes
    val problem = plan.problem
    val best = plan.bestZoom
    if (bytes != null) {
        val text = if (plan.isExact) R.string.download_size else R.string.download_size_about
        Text(stringResource(text, sizeText(bytes)), style = MaterialTheme.typography.titleMedium)
    } else if (problem != null && best != null && best >= VILLAGES_ZOOM) {
        Warning(stringResource(problem.message), stringResource(R.string.download_lower, best)) {
            actions.onEvent(DownloadMapUiEvent.ZoomChosen(best))
        }
    } else if (problem != null) {
        Warning(stringResource(problem.message), stringResource(R.string.download_other_area), actions.onBack)
    }
}

/** From here on, a base map has the paths, the small streams and the buildings. */
private const val PATHS_ZOOM = 14
private const val TRACKS_ZOOM = 12

/** With less detail, a map is of no use to find an animal. */
private const val VILLAGES_ZOOM = 10
