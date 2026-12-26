package org.pawtrace.feature.share.export

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.ChoiceRow
import org.pawtrace.core.designsystem.component.Done
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SectionTitle
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.domain.export.TrackFormat
import org.pawtrace.feature.share.Busy
import org.pawtrace.feature.share.Form
import org.pawtrace.feature.share.Inset
import org.pawtrace.feature.share.R
import org.pawtrace.feature.share.export.ExportTracksUiState.Ready
import kotlin.time.Instant

@Composable
internal fun ExportTracksScreen(
    state: ExportTracksUiState,
    onEvent: (ExportTracksUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.export_title), onBack = onBack)
    when (state) {
        is ExportTracksUiState.Loading -> {
            SkeletonList()
        }

        is ExportTracksUiState.Empty -> {
            EmptyState(stringResource(R.string.export_empty), stringResource(R.string.export_empty_text))
        }

        is Ready -> {
            Choice(state, onEvent)
        }
    }
}

@Composable
private fun Choice(
    state: Ready,
    onEvent: (ExportTracksUiEvent) -> Unit,
) = Form {
    Inset {
        state.outing?.let { Text(it, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall) }
        Text(stringResource(if (state.outing == null) R.string.export_why_animal else R.string.export_why_outing))
        state.part?.let { Text(partText(it)) }
    }
    Column {
        SectionTitle(R.string.export_animal)
        if (state.canChooseAll) {
            ChoiceRow(stringResource(R.string.export_all), state.chosen == null) {
                onEvent(ExportTracksUiEvent.AnimalChosen(null))
            }
        }
        state.animals.forEach { animal ->
            ChoiceRow(animal.name, animal.id == state.chosen) {
                onEvent(ExportTracksUiEvent.AnimalChosen(animal.id))
            }
        }
    }
    Column {
        SectionTitle(R.string.export_format)
        TrackFormat.entries.forEach { format ->
            ChoiceRow(stringResource(format.title), format == state.format, stringResource(format.help)) {
                onEvent(ExportTracksUiEvent.FormatChosen(format))
            }
        }
    }
    Inset {
        Progress(state.progress, onEvent)
        ActionButtonLarge(
            stringResource(R.string.export_save),
            { onEvent(ExportTracksUiEvent.SaveClicked) },
            Modifier.fillMaxWidth(),
            enabled = state.progress !is ExportProgress.Working,
        )
    }
}

@Composable
private fun Progress(
    progress: ExportProgress,
    onEvent: (ExportTracksUiEvent) -> Unit,
) {
    when (progress) {
        is ExportProgress.None -> {}

        is ExportProgress.Working -> {
            Busy(stringResource(R.string.export_working))
        }

        is ExportProgress.Nothing -> {
            Notice(stringResource(R.string.export_nothing))
        }

        is ExportProgress.Saved -> {
            Done(stringResource(R.string.export_saved))
        }

        is ExportProgress.Interrupted -> {
            Notice(stringResource(R.string.share_interrupted))
        }

        is ExportProgress.Failed -> {
            Problem(progress.error) { if (it == SuggestedAction.RETRY) onEvent(ExportTracksUiEvent.SaveClicked) }
        }
    }
}

/** The name of the outing says the day of the start. */
@Composable
private fun partText(part: ClosedRange<Instant>): String {
    val context = LocalContext.current
    val start = context.momentText(part.start, part.start)
    return stringResource(R.string.export_part, start, context.momentText(part.endInclusive, part.start))
}

private val TrackFormat.title: Int
    @StringRes get() =
        when (this) {
            TrackFormat.GPX -> R.string.export_gpx
            TrackFormat.GEOJSON -> R.string.export_geojson
            TrackFormat.CSV -> R.string.export_csv
        }

private val TrackFormat.help: Int
    @StringRes get() =
        when (this) {
            TrackFormat.GPX -> R.string.export_gpx_help
            TrackFormat.GEOJSON -> R.string.export_geojson_help
            TrackFormat.CSV -> R.string.export_csv_help
        }
