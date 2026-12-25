package org.pawtrace.core.designsystem.component

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.interval.IntervalProfile
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.interval.IntervalStatus

/** Whether a collar works faster than normal, and whether it has confirmed it (SDD §9.8). Usually, nothing. */
@Composable
fun IntervalMode(state: IntervalState?) {
    val text = state?.text ?: return
    if (state.isOutOfSync) {
        Notice(stringResource(text))
    } else {
        Text(stringResource(text), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val IntervalState.text: Int?
    @StringRes get() =
        when {
            isOutOfSync -> R.string.interval_out_of_sync
            status == IntervalStatus.CONFIRMED -> profile.confirmed
            status == IntervalStatus.PENDING -> profile.pending
            profile == IntervalProfile.OUTING -> R.string.interval_restoring_outing
            else -> R.string.interval_restoring
        }

private val IntervalProfile.confirmed: Int?
    get() =
        when (this) {
            IntervalProfile.NORMAL -> null
            IntervalProfile.OUTING -> R.string.interval_outing
            IntervalProfile.SEARCH -> R.string.interval_search
        }

private val IntervalProfile.pending: Int
    get() = if (this == IntervalProfile.SEARCH) R.string.interval_search_pending else R.string.interval_outing_pending
