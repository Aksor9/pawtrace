package org.pawtrace.feature.provisioning.collar

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.ErrorState
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.provisioning.NodeChange
import org.pawtrace.core.domain.provisioning.Readiness
import org.pawtrace.feature.provisioning.Block
import org.pawtrace.feature.provisioning.Change
import org.pawtrace.feature.provisioning.R
import org.pawtrace.core.designsystem.R as DesignR

/** What has to be done before setting up a collar, with the way to it. */
@Composable
internal fun Blocked(
    reason: Readiness,
    onRetry: () -> Unit,
    links: CollarSetupLinks,
) = when (reason) {
    is Readiness.NotConnected -> {
        Missing(R.string.collar_no_node, R.string.collar_no_node_text) {
            ActionButtonLarge(stringResource(R.string.setup_open_gateways), links.onOpenGateways)
        }
    }

    is Readiness.OutingInProgress -> {
        Missing(R.string.collar_outing, R.string.collar_outing_text)
    }

    is Readiness.NoGroup -> {
        Missing(R.string.collar_no_group, R.string.collar_no_group_text) {
            ActionButtonLarge(stringResource(R.string.setup_create_group), links.onOpenGroup)
        }
    }

    is Readiness.GatewayFirst -> {
        GatewayFirst(reason.differences, links.onOpenSetup)
    }

    is Readiness.Unread -> {
        ErrorState(reason.error, { onRetry() })
    }

    // It does not block anything.
    is Readiness.Ready -> {
        Unit
    }
}

@Composable
private fun Missing(
    @StringRes title: Int,
    @StringRes text: Int,
    action: (@Composable () -> Unit)? = null,
) = EmptyState(
    stringResource(title),
    stringResource(text),
    icon = painterResource(DesignR.drawable.ic_signal),
    action = action,
)

/** RF-PRV-05: the exact difference, and in which node. */
@Composable
private fun GatewayFirst(
    differences: List<NodeChange>,
    onOpenSetup: () -> Unit,
) = Column(Modifier.verticalScroll(rememberScrollState()).padding(top = Spacing.Medium)) {
    Block {
        Text(
            stringResource(R.string.collar_gateway_first),
            Modifier.semantics {
                heading()
            },
            style = MaterialTheme.typography.titleLarge,
        )
        Text(stringResource(R.string.collar_gateway_first_text))
        differences.forEach { Change(it, R.string.setup_has, R.string.setup_wanted) }
        ActionButtonLarge(stringResource(R.string.collar_open_setup), onOpenSetup, Modifier.fillMaxWidth())
    }
}
