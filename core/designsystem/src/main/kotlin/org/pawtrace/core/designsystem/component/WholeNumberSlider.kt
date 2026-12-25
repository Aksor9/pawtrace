package org.pawtrace.core.designsystem.component

import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import kotlin.math.roundToInt

/**
 * Chooses a whole number.
 *
 * @param text what the number means, for those who cannot see it.
 * @param onFinish the finger is no longer there.
 */
@Composable
fun WholeNumberSlider(
    value: Int,
    range: IntRange,
    name: String,
    text: String,
    onChange: (Int) -> Unit,
    onFinish: () -> Unit = {},
) = key(range) {
    val between = range.last - range.first - 1
    val state =
        rememberSliderState(
            value.toFloat(),
            // Too many marks look like a line.
            steps = if (between <= MAX_MARKS) between.coerceAtLeast(0) else 0,
            trackRange = range.first.toFloat()..range.last.toFloat(),
        )
    LaunchedEffect(value) { if (state.value.roundToInt() != value) state.value = value.toFloat() }
    Slider(
        state,
        onValueChange = {
            state.value = it
            onChange(it.roundToInt())
        },
        Modifier.semantics {
            contentDescription = name
            stateDescription = text
        },
        onValueChangeFinished = onFinish,
    )
}

private const val MAX_MARKS = 20
