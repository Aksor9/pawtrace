package org.pawtrace.feature.alerts.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SectionTitle
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.SwitchRow
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.component.Warning
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Severity
import org.pawtrace.feature.alerts.AlertsLinks
import org.pawtrace.feature.alerts.R
import org.pawtrace.feature.alerts.help
import org.pawtrace.feature.alerts.title
import org.pawtrace.core.designsystem.R as DesignR

@Composable
internal fun AlertsScreen(
    state: AlertsUiState,
    onEvent: (AlertsUiEvent) -> Unit,
    links: AlertsLinks,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.alerts), onBack = links.onBack)
    // Next to the title, wherever the list is scrolled to.
    state.error?.let {
        Box(Modifier.padding(Spacing.Medium)) { Problem(it) { onEvent(AlertsUiEvent.Retried) } }
    }
    if (state.isLoading) SkeletonList() else Content(state, onEvent, links)
}

@Composable
private fun Content(
    state: AlertsUiState,
    onEvent: (AlertsUiEvent) -> Unit,
    links: AlertsLinks,
) = LazyColumn(Modifier.fillMaxWidth()) {
    // The one that asks for nothing can be off if the user wants.
    if (state.access.blocked.any { it > Severity.INFO }) item { Blocked(links.phone::allowNotifications) }
    item { SectionTitle(R.string.alerts_now) }
    if (state.active.isEmpty()) item { Quiet() }
    items(state.active, key = { it.event.id.value }) { ActiveAlertItem(it, state, onEvent, links.onShowOnMap) }
    item { LogLink(links.onOpenLog) }
    item { SectionTitle(R.string.alerts_rules) }
    items(state.rules, key = { "rule ${it.rule.common.id.value}" }) { item ->
        RuleRow(
            item,
            state.settings[Defaults.UI_UNITS],
            onClick = { links.onOpenRule(item.rule.common.id) },
            onSwitch = { onEvent(AlertsUiEvent.RuleSwitched(item.rule, it)) },
        )
    }
    item { AddRule { links.onOpenRule(null) } }
    item { SectionTitle(R.string.alerts_sounds) }
    items(Severity.entries.reversed(), key = { it }) { SoundLink(it) { links.phone.changeSound(it) } }
    item { LockScreen(state, onEvent, links.phone::allowLockScreen) }
}

@Composable
private fun Blocked(onAllow: () -> Unit) =
    Box(Modifier.padding(Spacing.Medium)) {
        Warning(
            stringResource(R.string.alerts_blocked),
            stringResource(DesignR.string.action_allow_notifications),
            onAllow,
        )
    }

@Composable
private fun Quiet() =
    Text(stringResource(R.string.alerts_none), Modifier.padding(horizontal = Spacing.Medium, vertical = Spacing.Small))

@Composable
private fun LogLink(onClick: () -> Unit) =
    ListItem(
        onClick = onClick,
        supportingContent = { Text(stringResource(R.string.log_summary)) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    ) { Text(stringResource(R.string.log)) }

@Composable
private fun AddRule(onClick: () -> Unit) =
    ActionButtonLarge(
        stringResource(R.string.rule_add),
        onClick,
        Modifier.fillMaxWidth().padding(Spacing.Medium),
        icon = painterResource(DesignR.drawable.ic_add),
    )

/** Android keeps the sound of each severity, and only its own settings can change it. */
@Composable
private fun SoundLink(
    severity: Severity,
    onClick: () -> Unit,
) = ListItem(
    onClick = onClick,
    supportingContent = { Text(stringResource(severity.help)) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(stringResource(severity.title)) }

@Composable
private fun LockScreen(
    state: AlertsUiState,
    onEvent: (AlertsUiEvent) -> Unit,
    onAllow: () -> Unit,
) = Column {
    val isOn = state.settings[Defaults.ALERT_CRITICAL_FULL_SCREEN]
    SwitchRow(
        stringResource(R.string.lock_screen),
        isOn,
        stringResource(R.string.lock_screen_help),
    ) { onEvent(AlertsUiEvent.LockScreenSwitched(it)) }
    if (isOn && !state.access.canCoverLockScreen) {
        Box(Modifier.padding(Spacing.Medium)) {
            Warning(stringResource(R.string.lock_screen_blocked), stringResource(R.string.lock_screen_allow), onAllow)
        }
    }
}
