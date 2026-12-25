package org.pawtrace.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.format.intervalText
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.domain.outing.OutingModeCheck
import org.pawtrace.core.domain.search.FasterCost

/** Whether the collar of an animal is faster during its outings (RF-ACT-07), or why it can not be. */
@Composable
fun OutingModeSwitch(
    mode: OutingModeCheck,
    onSwitch: (Boolean) -> Unit,
) = SwitchRow(
    stringResource(R.string.interval_outing),
    mode.isOn,
    if (mode.isChannelPublic) {
        stringResource(AppError.PublicChannel.message)
    } else {
        stringResource(R.string.outing_mode_help, intervalText(mode.interval))
    },
    // What does nothing can still be turned off.
    isEnabled = mode.isOn || !mode.isChannelPublic,
    onSwitch,
)

/** Explains what the outing mode costs before it is turned on. Without a [cost], nothing. */
@Composable
fun OutingModeQuestionSheet(
    cost: FasterCost?,
    onAnswer: (Boolean) -> Unit,
) {
    if (cost != null) QuestionSheet(onClose = { onAnswer(false) }) { OutingModeQuestionText(cost, onAnswer) }
}

@Composable
fun OutingModeQuestionText(
    cost: FasterCost,
    onAnswer: (Boolean) -> Unit,
) {
    val question =
        CostQuestion(
            stringResource(R.string.outing_mode_question),
            stringResource(R.string.outing_mode_pace, intervalText(cost.interval)),
            R.string.outing_mode_battery,
            R.string.outing_mode_start,
            R.drawable.ic_route,
        )
    CostQuestionText(question, cost, isUrgent = false, onAnswer)
}
