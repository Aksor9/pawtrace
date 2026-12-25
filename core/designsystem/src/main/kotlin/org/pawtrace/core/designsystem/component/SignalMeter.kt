package org.pawtrace.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.format.ageText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.search.CollarSignal
import org.pawtrace.core.domain.search.SignalTrend
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Instant

/** Hot or cold, for the last metres (RF-GUI-03). It always says when that was. */
@Composable
fun SignalMeter(
    signal: CollarSignal,
    now: Instant,
    modifier: Modifier = Modifier,
) = Column(
    modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(Spacing.XSmall),
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val age = ageText((now - signal.heardAt).coerceAtLeast(Duration.ZERO))
    when (signal) {
        is CollarSignal.Direct -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(signal.words), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                signal.trend?.let { trend ->
                    Icon(painterResource(trend.icon), contentDescription = null)
                    Text(stringResource(trend.text), style = MaterialTheme.typography.titleMedium)
                }
            }
            Bars(signal.level)
            val detail =
                signal.snr?.let { stringResource(R.string.signal_rssi_snr, signal.rssi, it) }
                    ?: stringResource(R.string.signal_rssi, signal.rssi)
            Text(stringResource(R.string.signal_when, age, detail), color = muted)
        }

        is CollarSignal.Repeated -> {
            Text(stringResource(R.string.signal_repeated), style = MaterialTheme.typography.titleMedium)
            Text(age, color = muted)
        }
    }
}

/** What is not full keeps an edge, because the colour is not enough. */
@Composable
private fun Bars(level: Float) =
    Row(Modifier.fillMaxWidth().height(BAR_HEIGHT), Arrangement.spacedBy(Spacing.XSmall), Alignment.Bottom) {
        val full = ceil(level * BARS).toInt().coerceAtLeast(1)
        repeat(BARS) { index ->
            val color =
                if (index <
                    full
                ) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            val height = if (index < full) 1f else EMPTY_HEIGHT
            Box(Modifier.weight(1f).fillMaxHeight(height).background(color, MaterialTheme.shapes.extraSmall))
        }
    }

private val CollarSignal.Direct.words: Int
    @StringRes get() =
        when {
            level < WEAK -> R.string.signal_weak
            level < STRONG -> R.string.signal_medium
            else -> R.string.signal_strong
        }

private val SignalTrend.text: Int
    @StringRes get() =
        when (this) {
            SignalTrend.CLOSER -> R.string.signal_closer
            SignalTrend.STEADY -> R.string.signal_steady
            SignalTrend.FARTHER -> R.string.signal_farther
        }

private val SignalTrend.icon: Int
    @DrawableRes get() =
        when (this) {
            SignalTrend.CLOSER -> R.drawable.ic_trend_up
            SignalTrend.STEADY -> R.drawable.ic_trend_flat
            SignalTrend.FARTHER -> R.drawable.ic_trend_down
        }

private val BAR_HEIGHT = 20.dp
private const val BARS = 8
private const val EMPTY_HEIGHT = 0.4f
private const val WEAK = 1 / 3f
private const val STRONG = 2 / 3f
