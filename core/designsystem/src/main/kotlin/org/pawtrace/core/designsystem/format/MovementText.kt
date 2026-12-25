package org.pawtrace.core.designsystem.format

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.search.Movement
import org.pawtrace.core.domain.settings.Units
import kotlin.math.roundToInt

/** In the past, because now it can go another way. */
@Composable
fun movementText(
    movement: Movement,
    units: Units,
): String =
    when (movement) {
        is Movement.Still -> {
            stringResource(R.string.movement_still)
        }

        is Movement.Towards -> {
            val speed = speedText(movement.speedKmh.roundToInt().coerceAtLeast(1), units)
            // Android would break a line before the unit, or even after the bar of "km/h".
            val whole = speed.replace(" ", "\u00A0").replace("/", "/\u2060")
            stringResource(R.string.movement_towards, compassText(movement.directionDeg), whole)
        }
    }
