package org.pawtrace.feature.navigate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.component.BatteryBadge
import org.pawtrace.core.designsystem.component.BearingArrow
import org.pawtrace.core.designsystem.component.BigNumberSize
import org.pawtrace.core.designsystem.component.DirectionNumber
import org.pawtrace.core.designsystem.component.DistanceNumber
import org.pawtrace.core.designsystem.component.FreshnessBadge
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.format.accuracyText
import org.pawtrace.core.designsystem.format.ageText
import org.pawtrace.core.designsystem.format.compassText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.heightText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.format.movementText
import org.pawtrace.core.designsystem.format.screenDeg
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.device.Compass
import org.pawtrace.core.domain.search.AnimalSight
import org.pawtrace.core.domain.search.Movement
import org.pawtrace.core.domain.search.SearchAdvice
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.designsystem.R as DesignR

/** Always before where (P3), and as large as the distance (SDD §14.4). */
@Composable
internal fun When(sight: AnimalSight) =
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
        val status = sight.status
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            FreshnessBadge(status.freshness)
            status.battery?.let { BatteryBadge(it.percent, it.isLow) }
        }
        status.position?.let { Text(ageText(it.age), style = MaterialTheme.typography.displayMedium) }
    }

/** The arrow, or why there is none. */
@Composable
internal fun Way(
    sight: AnimalSight,
    compass: () -> Compass,
) {
    val bearing = sight.bearingDeg
    when {
        sight.status.position == null -> Text(stringResource(DesignR.string.position_none))

        sight.distanceM == null -> Notice(stringResource(DesignR.string.distance_unknown))

        // Inside the error of both GPS, an arrow turns without any sense.
        sight.isThere -> Text(stringResource(R.string.navigate_there), style = MaterialTheme.typography.headlineMedium)

        bearing != null -> Arrow(bearing, compass())
    }
}

@Composable
private fun Arrow(
    bearingDeg: Double,
    compass: Compass,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    val heading =
        when (compass) {
            is Compass.Steady -> compass.heading
            is Compass.Frozen -> compass.last
            is Compass.Starting, is Compass.Missing -> null
        }
    if (compass !is Compass.Missing) {
        // On a short screen it is smaller, so that the distance does not hide below.
        val size = (LocalWindowInfo.current.containerDpSize.height - THE_REST).coerceIn(ARROW_MIN, ARROW)
        // It keeps the place, so that nothing jumps when the compass starts.
        Box(Modifier.fillMaxWidth().padding(vertical = Spacing.Small), Alignment.Center) {
            Box(Modifier.size(size)) {
                heading?.let {
                    BearingArrow(
                        screenDeg(bearingDeg, it),
                        size = size,
                        isFrozen = compass is Compass.Frozen,
                    )
                }
            }
        }
    }
    val notice =
        when {
            compass is Compass.Missing -> R.string.navigate_no_compass
            compass is Compass.Frozen && heading == null -> R.string.navigate_calibrate
            compass is Compass.Frozen -> R.string.navigate_frozen
            else -> null
        }
    if (notice != null) {
        Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { Notice(stringResource(notice)) }
    }
}

@Composable
internal fun Where(
    sight: AnimalSight,
    units: Units,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    // Never side by side, because then they would move each time that the direction gets longer.
    sight.distanceM?.let { DistanceNumber(it, units, BigNumberSize.NAVIGATION) }
    sight.bearingDeg?.takeIf { !sight.isThere }?.let { DirectionNumber(it, BigNumberSize.NAVIGATION) }
    sight.heightAboveUserM?.let { Text(heightText(it, units), style = MaterialTheme.typography.titleMedium) }
    sight.movement?.let { Text(movementText(it, units), style = MaterialTheme.typography.titleMedium) }
    sight.status.position?.let { position ->
        val time = LocalContext.current.momentText(position.fix.fixTime, sight.now)
        val accuracy = accuracyText(position.uncertainty, units)
        Text(
            stringResource(R.string.navigate_where, time, accuracy),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (position.fix.timeApproximate) Notice(stringResource(DesignR.string.alert_approximate))
    }
    if (sight.status.isTrackerSuspect) Notice(stringResource(DesignR.string.tracker_suspect))
}

/** What to do now, the most useful first (RF-GUI-04). */
@Composable
internal fun Advice(sight: AnimalSight) {
    if (sight.advice.isEmpty()) return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(DesignR.drawable.ic_advice), contentDescription = null)
                Text(
                    stringResource(R.string.navigate_advice),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            sight.advice.forEach { Text(adviceText(it, sight)) }
        }
    }
}

@Composable
internal fun adviceText(
    advice: SearchAdvice,
    sight: AnimalSight,
): String =
    when (advice) {
        SearchAdvice.CONNECT -> {
            stringResource(R.string.advice_connect)
        }

        SearchAdvice.CLIMB -> {
            val name = sight.status.subject.name
            val silence = sight.lastHeardAt?.let { sight.now - it }
            if (silence == null) {
                stringResource(R.string.advice_climb_never, name)
            } else {
                stringResource(R.string.advice_climb, name, durationText(silence))
            }
        }

        SearchAdvice.GO_TO_LAST_POSITION -> {
            stringResource(R.string.advice_go)
        }

        SearchAdvice.FOLLOW_ITS_WAY -> {
            val way = sight.movement as? Movement.Towards
            stringResource(R.string.advice_follow_way, way?.let { compassText(it.directionDeg) }.orEmpty())
        }

        SearchAdvice.LOOK_AROUND -> {
            stringResource(R.string.advice_look)
        }

        SearchAdvice.RING -> {
            stringResource(R.string.advice_ring)
        }

        SearchAdvice.FOLLOW_SIGNAL -> {
            stringResource(R.string.advice_signal)
        }
    }

private val ARROW = 180.dp
private val ARROW_MIN = 96.dp

/** What the bars, the age and the distance need of the height of the window. */
private val THE_REST = 525.dp
