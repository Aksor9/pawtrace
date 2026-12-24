package org.pawtrace.feature.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.ConnectionChip
import org.pawtrace.core.designsystem.component.StatusChip
import org.pawtrace.core.designsystem.component.StatusTone
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.mesh.ConnectionState
import kotlin.time.Duration
import org.pawtrace.core.designsystem.R as DesignR

/** What the user must see at all times (RF-CON-07). */
@Composable
internal fun StatusBar(
    connection: ConnectionState,
    outingDuration: Duration?,
    onConnectionClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        verticalArrangement = Arrangement.spacedBy(Spacing.XSmall),
    ) {
        ConnectionChip(connection, onClick = onConnectionClick)
        outingDuration?.let {
            val text = stringResource(R.string.outing_chip, durationText(it))
            StatusChip(text, painterResource(DesignR.drawable.ic_timer), StatusTone.NEUTRAL)
        }
    }
}
