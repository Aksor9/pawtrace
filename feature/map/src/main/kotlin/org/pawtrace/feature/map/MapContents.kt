package org.pawtrace.feature.map

import androidx.compose.runtime.Composable
import org.pawtrace.core.designsystem.format.ageText
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.mapui.content.MapContent
import org.pawtrace.core.mapui.content.NodeMarker
import org.pawtrace.core.mapui.content.PlaceMarker
import org.pawtrace.core.mapui.content.SubjectMarker
import org.pawtrace.core.mapui.content.TrackLine
import org.pawtrace.core.mapui.content.UserMarker
import org.pawtrace.core.mapui.content.ZoneArea
import org.pawtrace.core.model.Heading

/** What the map draws. */
@Composable
internal fun MapUiState.toMapContent(heading: Heading?): MapContent =
    MapContent(
        subjects = items.mapNotNull { it.toMarker(isSelected = it.id == choices.selected) },
        tracks =
            items.mapNotNull { item ->
                tracks[item.id]?.let {
                    TrackLine(
                        item.status.subject.color
                            .toColor(),
                        it,
                    )
                }
            },
        user =
            user?.let {
                val facing = heading?.takeUnless { it.needsCalibration }?.trueDegrees
                UserMarker(it.location.position, it.location.accuracyM, facing)
            },
        zones = zones.map { ZoneArea(it.name, it.shape) },
        places = markers.map { PlaceMarker(it.name, it.iconKey, it.position) },
        nodes = nodes.map { NodeMarker(it.name, it.position, ageText(it.age)) },
    )

@Composable
private fun SubjectItem.toMarker(isSelected: Boolean): SubjectMarker? =
    status.position?.let { position ->
        SubjectMarker(
            id = id,
            name = status.subject.name,
            iconKey = status.subject.iconKey,
            color = status.subject.color.toColor(),
            position = position.fix.position,
            freshness = status.freshness,
            age = ageText(position.age),
            uncertaintyM = (position.uncertainty as? PositionUncertainty.Known)?.radiusM,
            isSelected = isSelected,
        )
    }
