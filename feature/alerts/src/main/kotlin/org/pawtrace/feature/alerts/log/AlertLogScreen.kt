package org.pawtrace.feature.alerts.log

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.alertText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.feature.alerts.R
import org.pawtrace.feature.alerts.title
import kotlin.time.Instant
import org.pawtrace.core.designsystem.R as DesignR

@Composable
fun AlertLogRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AlertLogViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AlertLogScreen(state, onBack, modifier)
}

@Composable
internal fun AlertLogScreen(
    state: AlertLogUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.log), onBack = onBack)
    when {
        state.isLoading -> SkeletonList()
        state.alerts.isEmpty() -> NoAlerts()
        else -> Alerts(state)
    }
}

@Composable
private fun NoAlerts() =
    EmptyState(
        stringResource(R.string.log_none),
        stringResource(R.string.log_none_text),
        Modifier.verticalScroll(rememberScrollState()),
        icon = painterResource(DesignR.drawable.ic_check),
    )

@Composable
private fun Alerts(state: AlertLogUiState) =
    LazyColumn(Modifier.fillMaxWidth()) {
        items(state.alerts, key = { it.event.id.value }) { alert ->
            PastAlertRow(alert, state)
            HorizontalDivider()
        }
    }

@Composable
private fun PastAlertRow(
    alert: PastAlert,
    state: AlertLogUiState,
) {
    val event = alert.event
    val text = LocalContext.current.alertText(event, alert.subjectName, state.units, state.now)
    ListItem(
        leadingContent = {
            Icon(painterResource(DesignR.drawable.ic_warning), contentDescription = null)
        },
        supportingContent = {
            Column {
                text.text?.let { Text(it) }
                Text(event.story(state.now))
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    ) { Text(text.title) }
}

/** When it began, when the user saw it and when it ended (RF-ALR-09). */
@Composable
private fun AlertEvent.story(now: Instant): String {
    val context = LocalContext.current
    val seenAt = acknowledgedAt
    val endedAt = resolvedAt
    return listOf(
        stringResource(
            R.string.alert_severity_began,
            stringResource(severity.title),
            stringResource(R.string.alert_began, context.momentText(triggeredAt, now)),
        ),
        if (seenAt == null) {
            stringResource(R.string.alert_not_seen)
        } else {
            stringResource(R.string.alert_seen, context.momentText(seenAt, now))
        },
        if (endedAt == null) {
            stringResource(R.string.alert_goes_on)
        } else {
            stringResource(R.string.alert_ended, context.momentText(endedAt, now))
        },
    ).joinToString(" ")
}
