package org.pawtrace.feature.outings.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.format.alertText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.outing.OutingAlert
import org.pawtrace.feature.outings.R

@Composable
internal fun Alerts(
    alerts: List<OutingAlert>,
    state: SummaryUiState.Content,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    val context = LocalContext.current
    val title = Modifier.semantics { heading() }
    Text(stringResource(R.string.summary_alerts), title, style = MaterialTheme.typography.titleMedium)
    if (alerts.isEmpty()) Text(stringResource(R.string.summary_no_alerts))
    alerts.forEach { alert ->
        val text = context.alertText(alert.event, alert.subjectName, state.units, state.now)
        val time = context.momentText(alert.event.triggeredAt, state.summary.outing.startedAt)
        Text(stringResource(R.string.summary_alert, time, text.title))
    }
}
