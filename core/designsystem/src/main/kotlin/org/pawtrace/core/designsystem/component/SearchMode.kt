package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.intervalText
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.search.AnimalSight
import org.pawtrace.core.domain.search.SearchRequest
import org.pawtrace.core.domain.tracking.SubjectStatus
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Turns on the search of one animal, or says how it goes, also when its collar has to go back (RF-ACT-05). */
@Composable
fun SearchControl(
    sight: AnimalSight,
    onRequest: (SearchRequest) -> Unit,
) {
    val status = sight.status
    val id = status.subject.id
    if (sight.controls == null) return
    if (status.searchLeft != null) {
        SearchBanner(status, onStop = { onRequest(SearchRequest.Stop(id)) })
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
        IntervalMode(status.intervals)
        if (sight.isChannelPublic) {
            Text(stringResource(AppError.PublicChannel.message), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            ActionButtonLarge(
                stringResource(R.string.search_start),
                { onRequest(SearchRequest.Start(id)) },
                Modifier.fillMaxWidth(),
                painterResource(R.drawable.ic_search_mode),
                urgent = true,
            )
        }
    }
}

/** How the search of an animal goes and until when, with the way to end it (SDD §14.6). Without one, nothing. */
@Composable
fun SearchBanner(
    status: SubjectStatus,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val left = status.searchLeft ?: return
    val intervals = status.intervals ?: return
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.secondaryContainer),
    ) {
        val padded = Modifier.fillMaxWidth().padding(Spacing.Medium)
        if (hasLargeFont) {
            Column(padded, Arrangement.spacedBy(Spacing.Small)) {
                HowItGoes(intervals, left)
                TurnOff(status.subject.name, onStop)
            }
        } else {
            Row(padded, Arrangement.spacedBy(Spacing.Small), Alignment.CenterVertically) {
                HowItGoes(intervals, left, Modifier.weight(1f))
                TurnOff(status.subject.name, onStop)
            }
        }
    }
}

@Composable
private fun HowItGoes(
    intervals: IntervalState,
    left: Duration,
    modifier: Modifier = Modifier,
) = Row(modifier, Arrangement.spacedBy(Spacing.Small)) {
    Icon(painterResource(R.drawable.ic_search_mode), contentDescription = null)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
        Text(stringResource(R.string.interval_search), style = MaterialTheme.typography.titleMedium)
        val pace = intervalText(intervals.requested.positionSec.seconds)
        // Its last minute is still a minute.
        Text(stringResource(R.string.search_pace, pace, durationText(left.coerceAtLeast(1.minutes))))
        val progress =
            when {
                intervals.isOutOfSync -> R.string.interval_out_of_sync
                intervals.status == IntervalStatus.CONFIRMED -> R.string.search_confirmed
                else -> R.string.search_pending
            }
        Text(stringResource(progress), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}

@Composable
private fun TurnOff(
    name: String,
    onClick: () -> Unit,
) {
    val whose = stringResource(R.string.search_stop_whose, name)
    OutlinedButton(
        onClick,
        Modifier.heightIn(min = TouchTarget.Critical).semantics { contentDescription = whose },
        colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalContentColor.current),
        border = BorderStroke(PawTraceTheme.borders.normal, LocalContentColor.current),
        contentPadding = PaddingValues(horizontal = Spacing.Medium),
    ) { Text(stringResource(R.string.search_stop)) }
}
