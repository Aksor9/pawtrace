package org.pawtrace.core.designsystem.component

import androidx.annotation.DrawableRes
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
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.intervalText
import org.pawtrace.core.designsystem.format.percentText
import org.pawtrace.core.designsystem.format.secondsText
import org.pawtrace.core.designsystem.format.wholeHoursText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.search.BatteryCost
import org.pawtrace.core.domain.search.FasterCost
import org.pawtrace.core.domain.search.RadioCost
import org.pawtrace.core.domain.search.SearchQuestion
import org.pawtrace.core.domain.search.SearchRequest

/** Explains what a search costs before the first one (SDD §14.6). Without a [question], nothing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchQuestionSheet(
    question: SearchQuestion?,
    onRequest: (SearchRequest) -> Unit,
) {
    if (question == null) return
    ModalBottomSheet(
        onDismissRequest = { onRequest(SearchRequest.Decline) },
        // Half of an explanation would hide the buttons.
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    ) { SearchQuestionText(question, onRequest) }
}

@Composable
fun SearchQuestionText(
    question: SearchQuestion,
    onRequest: (SearchRequest) -> Unit,
) = Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
    val isForAll = question.target == null
    val cost = question.cost
    Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        Arrangement.spacedBy(Spacing.Medium),
    ) {
        Text(
            stringResource(if (isForAll) R.string.search_question_all else R.string.search_question_one),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        val pace = if (isForAll) R.string.search_question_pace_all else R.string.search_question_pace_one
        Text(stringResource(pace, intervalText(cost.interval), durationText(question.duration)))
        CostOnTheRadio(cost)
        CostOfTheBattery(cost.battery, isForAll)
    }
    ActionButtonLarge(
        stringResource(R.string.search_start),
        { onRequest(SearchRequest.Accept) },
        Modifier.fillMaxWidth(),
        painterResource(R.drawable.ic_search_mode),
        urgent = true,
    )
    SecondaryActionLarge(
        stringResource(R.string.search_decline),
        { onRequest(SearchRequest.Decline) },
        Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CostOnTheRadio(cost: FasterCost) {
    val radio = cost.radio
    Cost(
        if (radio?.isOverLimit == true) R.drawable.ic_warning else R.drawable.ic_signal,
        stringResource(R.string.search_radio),
        if (radio == null) stringResource(R.string.search_radio_unknown) else radio.sentences().joinToString(" "),
    )
}

@Composable
private fun RadioCost.sentences(): List<String> {
    val allowed = limit
    return listOfNotNull(
        stringResource(R.string.search_radio_share, secondsText(airtime), percentText(share)),
        allowed?.let {
            stringResource(
                if (isOverLimit) R.string.search_radio_over else R.string.search_radio_limit,
                percentText(it),
            )
        },
        if (total > share) stringResource(R.string.search_radio_total, percentText(total)) else null,
    )
}

@Composable
private fun CostOfTheBattery(
    battery: BatteryCost?,
    isForAll: Boolean,
) = Cost(
    R.drawable.ic_battery,
    stringResource(R.string.search_battery),
    if (battery == null) {
        stringResource(R.string.search_battery_unknown)
    } else {
        stringResource(
            if (isForAll) R.string.search_battery_all else R.string.search_battery_one,
            wholeHoursText(battery.faster),
            wholeHoursText(battery.usual),
        )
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
