package org.pawtrace.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.format.commandText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.command.CollarControls
import org.pawtrace.core.domain.command.CommandReport
import org.pawtrace.core.domain.mesh.CommandStatus
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.DurationUnit
import kotlin.time.Instant

/**
 * What the user can ask a collar, with how it goes (RF-ACT-01, RF-ACT-02). Who is running after a dog does not
 * look at the screen all the time, so the phone also vibrates when there is news (SDD §14.4).
 */
@Composable
fun CollarActions(
    controls: CollarControls,
    now: Instant,
    onRequestPosition: () -> Unit,
    onRing: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier, Arrangement.spacedBy(Spacing.Medium)) {
    val rest = controls.restsUntil?.minus(now)?.takeIf { it.isPositive() }
    CollarAction(controls.position, now, rest?.let { stringResource(R.string.command_rests, durationText(it.up())) }) {
        ActionButtonLarge(
            stringResource(R.string.request_position),
            onRequestPosition,
            Modifier.fillMaxWidth(),
            painterResource(R.drawable.ic_locate),
            enabled = rest == null && controls.position.isOver,
        )
    }
    if (controls.hasBuzzer) {
        CollarAction(controls.ring, now) {
            SecondaryActionLarge(R.string.ring_collar, R.drawable.ic_bell, onRing, enabled = controls.ring.isOver)
        }
    }
}

/** One that does not compete with the main one of the screen, but also for gloves. */
@Composable
private fun SecondaryActionLarge(
    @StringRes text: Int,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    enabled: Boolean,
) = OutlinedButton(
    onClick,
    Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical),
    enabled,
    shape = RoundedCornerShape(16.dp),
) {
    Icon(painterResource(icon), contentDescription = null, Modifier.size(24.dp))
    Spacer(Modifier.width(Spacing.Small))
    Text(stringResource(text), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
}

@Composable
private fun CollarAction(
    report: CommandReport?,
    now: Instant,
    advice: String? = null,
    button: @Composable () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
    button()
    Vibration(report)
    val context = LocalContext.current
    val news = listOfNotNull(report?.let { context.commandText(it, now) }, advice)
    if (news.isNotEmpty()) {
        Text(
            news.joinToString(" "),
            // The user is told without looking for it.
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Nothing happens with what was already over when the screen opened. */
@Composable
private fun Vibration(report: CommandReport?) {
    val haptics = LocalHapticFeedback.current
    val finishedAt = report?.record?.finishedAt
    val known = remember { finishedAt }
    LaunchedEffect(finishedAt) {
        if (finishedAt == null || finishedAt == known) return@LaunchedEffect
        val isDone = report.record.status in GOOD_NEWS
        haptics.performHapticFeedback(if (isDone) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
    }
}

private val CommandReport?.isOver: Boolean get() = this == null || record.isFinished

/** In whole minutes. A second before the time, the collar would say nothing. */
private fun Duration.up(): Duration = ceil(toDouble(DurationUnit.MINUTES)).minutes

private val GOOD_NEWS = setOf(CommandStatus.ANSWERED, CommandStatus.ACKNOWLEDGED)
