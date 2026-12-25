package org.pawtrace.feature.provisioning.collar

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.SecondaryActionLarge
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.provisioning.CollarProblem
import org.pawtrace.feature.provisioning.NotKept
import org.pawtrace.feature.provisioning.R
import org.pawtrace.core.designsystem.R as DesignR

/** How the collar does in the mesh, what to look at if something is missing, and what comes next. */
@Composable
internal fun Check(
    state: CollarSetupUiState.Checking,
    onEvent: (CollarSetupUiEvent) -> Unit,
    links: CollarSetupLinks,
) {
    val check = state.check
    Text(state.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    Text(
        stringResource(
            when {
                check.isComplete -> R.string.collar_works
                check.isOver -> R.string.collar_fails
                else -> R.string.collar_checking
            },
        ),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (!check.isOver) LinearProgressIndicator(Modifier.fillMaxWidth())
    Line(R.string.collar_heard, check.isHeard)
    Line(R.string.collar_obeys, check.obeys)
    Line(R.string.collar_position, check.position != null)
    if (state.missing.isNotEmpty()) NotKept(state.missing)
    check.problem?.let { problem ->
        Notice(stringResource(problem.help))
        ActionButtonLarge(
            stringResource(R.string.collar_look_again),
            { onEvent(CollarSetupUiEvent.LookAgainClicked) },
            Modifier.fillMaxWidth(),
        )
    }
    if (check.leavesBluetooth) Text(stringResource(R.string.collar_bluetooth_off))
    if (check.isOver) Next(state, onEvent, links)
}

@Composable
private fun Line(
    @StringRes text: Int,
    isDone: Boolean,
) = Row(
    Modifier.semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(Spacing.Medium),
    Alignment.CenterVertically,
) {
    val state = stringResource(if (isDone) R.string.collar_done else R.string.collar_waiting)
    Icon(painterResource(if (isDone) DesignR.drawable.ic_check_circle else DesignR.drawable.ic_timer), null)
    Text(stringResource(text), Modifier.weight(1f))
    Text(state, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A collar that only lacks its first position is as good as one that has it. */
@Composable
private fun Next(
    state: CollarSetupUiState.Checking,
    onEvent: (CollarSetupUiEvent) -> Unit,
    links: CollarSetupLinks,
) {
    val fullWidth = Modifier.fillMaxWidth()
    if (state.check.obeys && state.isWorn) {
        ActionButtonLarge(stringResource(R.string.setup_finish), links.onBack, fullWidth)
    } else if (state.check.obeys) {
        val isMain = state.check.isComplete
        val add = { links.onNewAnimal(state.collar) }
        if (isMain) {
            ActionButtonLarge(stringResource(R.string.collar_new_animal), add, fullWidth)
        } else {
            SecondaryActionLarge(stringResource(R.string.collar_new_animal), add, fullWidth)
        }
        if (state.hasAnimals) {
            SecondaryActionLarge(
                stringResource(R.string.collar_old_animal),
                { links.onOpenNode(state.collar) },
                fullWidth,
            )
        }
    }
    SecondaryActionLarge(
        stringResource(R.string.collar_another),
        { onEvent(CollarSetupUiEvent.AnotherClicked) },
        fullWidth,
    )
}

private val CollarProblem.help: Int
    get() =
        when (this) {
            CollarProblem.NOT_HEARD -> R.string.collar_not_heard
            CollarProblem.NO_ORDERS -> R.string.collar_no_orders
            CollarProblem.NO_POSITION -> R.string.collar_no_position
        }
