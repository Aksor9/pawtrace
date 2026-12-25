package org.pawtrace.feature.map.animal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.component.BatteryBadge
import org.pawtrace.core.designsystem.component.BearingArrow
import org.pawtrace.core.designsystem.component.BigNumber
import org.pawtrace.core.designsystem.component.FreshnessBadge
import org.pawtrace.core.designsystem.component.IntervalMode
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.SubjectAvatar
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.format.ageText
import org.pawtrace.core.designsystem.format.compassText
import org.pawtrace.core.designsystem.format.distanceQuantity
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.search.AnimalSight
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.Heading
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.feature.map.R
import org.pawtrace.feature.map.accuracyText
import org.pawtrace.feature.map.arrowDeg
import org.pawtrace.feature.map.toColor
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.time.Duration
import org.pawtrace.core.designsystem.R as DesignR

/** When it was there, always before where (P3). */
@Composable
internal fun LastSeen(
    sight: AnimalSight,
    units: Units,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    val status = sight.status
    val subject = status.subject
    val position = status.position
    Row(
        Modifier.fillMaxWidth(),
        Arrangement.spacedBy(Spacing.Medium),
        Alignment.CenterVertically,
    ) {
        val icon = SubjectIcons.painter(subject.iconKey)
        SubjectAvatar(subject.name, subject.color.toColor(), icon = icon, photoUri = subject.photoUri, size = PHOTO)
        Column(Modifier.weight(1f), Arrangement.spacedBy(Spacing.XSmall)) {
            FreshnessBadge(status.freshness)
            if (position != null) Text(ageText(position.age), style = MaterialTheme.typography.headlineMedium)
            status.battery?.let { BatteryBadge(it.percent, it.isLow) }
        }
    }
    if (position == null) {
        Text(stringResource(R.string.animal_no_position))
    } else {
        val time = LocalContext.current.momentText(position.fix.fixTime, sight.now)
        Text(
            stringResource(R.string.where, time, accuracyText(position.uncertainty, units)),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (position.fix.timeApproximate) Notice(stringResource(DesignR.string.alert_approximate))
    }
    if (status.isTrackerSuspect) Notice(stringResource(DesignR.string.tracker_suspect))
    IntervalMode(status.intervals)
}

/** How far it is, and which way. */
@Composable
internal fun FromHere(
    sight: AnimalSight,
    units: Units,
    heading: () -> Heading?,
) {
    val distanceM = sight.distanceM
    if (distanceM != null) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
            verticalArrangement = Arrangement.spacedBy(Spacing.Small),
        ) {
            val quantity = distanceQuantity(distanceM, units, LocalConfiguration.current.locales[0])
            BigNumber(stringResource(R.string.animal_distance), quantity.value, stringResource(quantity.unit))
            sight.bearingDeg?.let { bearing ->
                val degrees = stringResource(R.string.animal_degrees, bearing.roundToInt().mod(FULL_TURN))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    arrowDeg(bearing, heading())?.let { BearingArrow(it, size = ARROW) }
                    BigNumber(stringResource(R.string.animal_direction), degrees, compassText(bearing))
                }
            }
        }
    } else if (sight.status.position != null) {
        Text(stringResource(R.string.animal_no_distance))
    }
}

/** Its way lately, with the north up. It needs no map of the area. */
@Composable
internal fun TrackSketch(
    sight: AnimalSight,
    duration: Duration,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    Text(
        stringResource(R.string.animal_track, durationText(duration)),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    val color =
        PawTraceTheme.subjectColor(
            sight.status.subject.color
                .toColor(),
        )
    val edge = MaterialTheme.colorScheme.onSurface
    Card(Modifier.fillMaxWidth().height(SKETCH_HEIGHT)) {
        Box(Modifier.fillMaxSize().padding(Spacing.Medium)) {
            Canvas(Modifier.fillMaxSize().padding(DOT)) {
                val points = sight.track.fitIn(size)
                val way =
                    Path().apply {
                        moveTo(points.first().x, points.first().y)
                        points.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                // With an edge, because the colour of an animal can be any.
                listOf(edge to LINE + EDGE, color to LINE).forEach { (color, width) ->
                    drawPath(way, color, style = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                drawCircle(edge, (DOT + EDGE / 2).toPx(), points.last())
                drawCircle(color, DOT.toPx(), points.last())
            }
            Icon(
                painterResource(DesignR.drawable.ic_north),
                stringResource(R.string.animal_north_up),
                Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

/** With the same scale in both directions, and in the middle. For a few kilometres, the Earth is flat. */
internal fun List<LatLonE7>.fitIn(size: Size): List<Offset> {
    val narrowing = cos(Math.toRadians(first().latitude))
    val across = map { it.longitude * narrowing }
    val down = map { -it.latitude }
    val width = across.max() - across.min()
    val height = down.max() - down.min()
    // It has not moved.
    if (width == 0.0 && height == 0.0) return map { size.center }
    val scale = minOf(size.width / width, size.height / height)
    val left = (size.width - width * scale) / 2
    val top = (size.height - height * scale) / 2
    return across.zip(down) { x, y ->
        Offset((left + (x - across.min()) * scale).toFloat(), (top + (y - down.min()) * scale).toFloat())
    }
}

private val PHOTO = 72.dp
private val ARROW = 40.dp
private val SKETCH_HEIGHT = 200.dp
private val LINE = 4.dp
private val EDGE = 2.dp
private val DOT = 7.dp
private const val FULL_TURN = 360
