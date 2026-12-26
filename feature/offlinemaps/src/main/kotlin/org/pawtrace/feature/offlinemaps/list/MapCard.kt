package org.pawtrace.feature.offlinemaps.list

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.format.sizeText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.map.error
import org.pawtrace.core.domain.map.isPausedByUser
import org.pawtrace.core.domain.map.isPending
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.feature.offlinemaps.Progress
import org.pawtrace.feature.offlinemaps.R
import org.pawtrace.feature.offlinemaps.label
import kotlin.math.roundToInt

/** One map, with what the user can do with it. */
@Composable
internal fun MapCard(
    map: ShownMap,
    actions: OfflineMapsActions,
) = Panel {
    val region = map.region
    Text(region.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    Text(details(region), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(statusText(map))
    if (region.status == RegionStatus.DOWNLOADING) Progress(map.progress)
    if (region.status == RegionStatus.FATAL_ERROR) region.error?.let { Notice(stringResource(it.message)) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        DownloadActions(region, actions)
        if (region.filePath != null) {
            Action(R.string.maps_rename) { actions.openDialog(MapDialog.Rename(region)) }
            if (!region.isPending) {
                KindAction(region, actions.onEvent)
                Action(R.string.maps_delete) { actions.openDialog(MapDialog.Delete(region)) }
            }
        }
    }
}

@Composable
internal fun ImportCard(
    progress: Float?,
    onCancel: () -> Unit,
) = Panel {
    Text(stringResource(R.string.maps_importing), style = MaterialTheme.typography.titleMedium)
    Progress(progress)
    Action(R.string.maps_cancel, onClick = onCancel)
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) =
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small), content = content)
    }

/** The next step of the download, if there is one. */
@Composable
private fun DownloadActions(
    region: OfflineRegion,
    actions: OfflineMapsActions,
) {
    val resume = { actions.onEvent(OfflineMapsUiEvent.ResumeClicked(region.id)) }
    when {
        region.isPending -> {
            // At the end it can not be paused, but without its button "Cancel" would jump under the finger.
            Action(R.string.maps_pause, isEnabled = region.status != RegionStatus.VERIFYING) {
                actions.onEvent(OfflineMapsUiEvent.PauseClicked(region.id))
            }
        }

        region.isPausedByUser -> {
            Action(R.string.maps_resume, onClick = resume)
        }

        region.status == RegionStatus.OUTDATED -> {
            Action(R.string.maps_update, onClick = resume)
        }

        region.status != RegionStatus.COMPLETED -> {
            Action(R.string.maps_retry, onClick = resume)
        }
    }
    val isDone = region.status in setOf(RegionStatus.COMPLETED, RegionStatus.OUTDATED)
    if (!isDone) {
        Action(R.string.maps_cancel) {
            // The user loses nothing if the previous map stays.
            if (region.filePath == null) {
                actions.openDialog(MapDialog.Cancel(region))
            } else {
                actions.onEvent(OfflineMapsUiEvent.CancelClicked(region.id))
            }
        }
    }
}

/** The app can not tell the heights from the pictures in a file that does not say it. */
@Composable
private fun KindAction(
    region: OfflineRegion,
    onEvent: (OfflineMapsUiEvent) -> Unit,
) {
    if (region.sourceId != MapSourceId.FILE || region.look.kind == MapSourceKind.VECTOR) return
    val isRelief = region.look.kind == MapSourceKind.ELEVATION
    val other = if (isRelief) MapSourceKind.RASTER else MapSourceKind.ELEVATION
    Action(if (isRelief) R.string.maps_is_image else R.string.maps_is_relief) {
        onEvent(OfflineMapsUiEvent.KindChanged(region.id, other))
    }
}

@Composable
private fun Action(
    @StringRes text: Int,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
) = TextButton(onClick, Modifier.heightIn(min = TouchTarget.Minimum), isEnabled) { Text(stringResource(text)) }

@Composable
private fun details(region: OfflineRegion): String {
    val kind = stringResource(region.look.kind.label)
    return if (region.sizeBytes > 0) {
        stringResource(R.string.maps_details, kind, region.maxZoom, sizeText(region.sizeBytes))
    } else {
        stringResource(R.string.maps_details_unsized, kind, region.maxZoom)
    }
}

@Composable
private fun statusText(map: ShownMap): String {
    val region = map.region
    return when (region.status) {
        RegionStatus.QUEUED -> {
            stringResource(R.string.maps_queued)
        }

        RegionStatus.DOWNLOADING -> {
            if (map.progress == null) {
                stringResource(R.string.maps_downloading)
            } else {
                stringResource(R.string.maps_downloading_percent, (map.progress * PERCENT).roundToInt())
            }
        }

        RegionStatus.PAUSED, RegionStatus.RETRYABLE_ERROR -> {
            stringResource(if (region.isPausedByUser) R.string.maps_paused else R.string.maps_waiting)
        }

        RegionStatus.VERIFYING -> {
            stringResource(R.string.maps_verifying)
        }

        RegionStatus.COMPLETED -> {
            stringResource(R.string.maps_ready)
        }

        RegionStatus.OUTDATED -> {
            stringResource(R.string.maps_outdated)
        }

        RegionStatus.FATAL_ERROR, RegionStatus.CANCELLED -> {
            stringResource(R.string.maps_not_downloaded)
        }
    }
}

private const val PERCENT = 100
