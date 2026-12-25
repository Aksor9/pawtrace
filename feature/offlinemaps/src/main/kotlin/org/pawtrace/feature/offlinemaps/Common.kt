package org.pawtrace.feature.offlinemaps

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.model.MapSourceKind
import kotlin.math.roundToInt

// What the screens of this feature share.

@get:StringRes
internal val MapSourceKind.label: Int
    get() =
        when (this) {
            MapSourceKind.VECTOR -> R.string.maps_kind_vector
            MapSourceKind.RASTER -> R.string.maps_kind_raster
            MapSourceKind.ELEVATION -> R.string.maps_kind_elevation
        }

/** Asks before doing something. It closes after any answer. */
@Composable
internal fun ChoiceDialog(
    title: String,
    @StringRes confirm: Int,
    onConfirm: () -> Unit,
    onClose: () -> Unit,
    @StringRes dismiss: Int = R.string.maps_cancel,
    isReady: Boolean = true,
    content: @Composable () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(title) },
    text = { Column(Modifier.verticalScroll(rememberScrollState())) { content() } },
    confirmButton = {
        DialogButton(confirm, isReady) {
            onConfirm()
            onClose()
        }
    },
    dismissButton = { DialogButton(dismiss, onClick = onClose) },
)

@Composable
private fun DialogButton(
    @StringRes text: Int,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
) = TextButton(onClick, Modifier.heightIn(min = TouchTarget.Minimum), isEnabled) { Text(stringResource(text)) }

/** @param fraction from 0 to 1, or `null` if nobody knows it. */
@Composable
internal fun Progress(fraction: Float?) =
    if (fraction == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator(progress = { fraction }, Modifier.fillMaxWidth())
    }

/**
 * Chooses a whole number.
 *
 * @param text what the number means, for those who can not see it.
 * @param onFinish the finger is no longer there.
 */
@Composable
internal fun WholeNumberSlider(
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
