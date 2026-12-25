package org.pawtrace.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.format.percentText
import org.pawtrace.core.designsystem.format.secondsText
import org.pawtrace.core.designsystem.format.wholeHoursText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.search.BatteryCost
import org.pawtrace.core.domain.search.FasterCost
import org.pawtrace.core.domain.search.RadioCost

/** The words of a question about making a collar faster. */
internal class CostQuestion(
    val title: String,
    /** How often the collar will speak, and until when. */
    val pace: String,
    /** With how long the battery lasts then, and how long it lasts now. */
    @field:StringRes val battery: Int,
    @field:StringRes val yes: Int,
    @field:DrawableRes val icon: Int,
)

/** From below, and whole: half of an explanation would hide the buttons. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuestionSheet(
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) = ModalBottomSheet(
    onDismissRequest = onClose,
    sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
) { content() }

/** What it costs to hear a collar more often, before the user decides it (SDD §9.8). */
@Composable
internal fun CostQuestionText(
    question: CostQuestion,
    cost: FasterCost,
    isUrgent: Boolean,
    onAnswer: (Boolean) -> Unit,
) = Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
    Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        Arrangement.spacedBy(Spacing.Medium),
    ) {
        Text(
            question.title,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        Text(question.pace)
        CostOnTheRadio(cost)
        CostOfTheBattery(cost.battery, question.battery)
    }
    ActionButtonLarge(
        stringResource(question.yes),
        { onAnswer(true) },
        Modifier.fillMaxWidth(),
        painterResource(question.icon),
        urgent = isUrgent,
    )
    SecondaryActionLarge(stringResource(R.string.cost_decline), { onAnswer(false) }, Modifier.fillMaxWidth())
}

@Composable
private fun CostOnTheRadio(cost: FasterCost) {
    val radio = cost.radio
    Cost(
        if (radio?.isOverLimit == true) R.drawable.ic_warning else R.drawable.ic_signal,
        stringResource(R.string.cost_radio),
        if (radio == null) stringResource(R.string.cost_radio_unknown) else radio.sentences().joinToString(" "),
    )
}

@Composable
private fun RadioCost.sentences(): List<String> {
    val allowed = limit
    return listOfNotNull(
        stringResource(R.string.cost_radio_share, secondsText(airtime), percentText(share)),
        allowed?.let {
            stringResource(
                if (isOverLimit) R.string.cost_radio_over else R.string.cost_radio_limit,
                percentText(it),
            )
        },
        if (total > share) stringResource(R.string.cost_radio_total, percentText(total)) else null,
    )
}

@Composable
private fun CostOfTheBattery(
    battery: BatteryCost?,
    @StringRes text: Int,
) = Cost(
    R.drawable.ic_battery,
    stringResource(R.string.cost_battery),
    if (battery == null) {
        stringResource(R.string.cost_battery_unknown)
    } else {
        stringResource(text, wholeHoursText(battery.faster), wholeHoursText(battery.usual))
    },
)

@Composable
private fun Cost(
    @DrawableRes icon: Int,
    title: String,
    text: String,
) = Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
    Icon(painterResource(icon), contentDescription = null)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text)
    }
}
