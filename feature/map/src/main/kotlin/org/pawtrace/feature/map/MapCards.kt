package org.pawtrace.feature.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.component.SubjectRow
import org.pawtrace.core.designsystem.format.compassText
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.Heading

/** The essentials about the animal whose marker was touched (SDD §14.3). */
@Composable
internal fun SubjectCard(
    item: SubjectItem,
    isFollowed: Boolean,
    units: Units,
    heading: () -> Heading?,
    onEvent: (MapUiEvent) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) = FloatingCard(
    modifier,
    actions = {
        TextButton({ onEvent(MapUiEvent.CardClosed) }, Modifier.heightIn(min = TouchTarget.Minimum)) {
            Text(stringResource(R.string.close))
        }
        FilledTonalButton(
            onClick = { onEvent(MapUiEvent.FollowToggled(item.id)) },
            modifier = Modifier.heightIn(min = TouchTarget.Minimum),
            enabled = item.place != null,
        ) {
            Text(stringResource(if (isFollowed) R.string.following else R.string.follow))
        }
        FilledTonalButton(onOpen, Modifier.heightIn(min = TouchTarget.Minimum)) {
            Text(stringResource(R.string.open_animal))
        }
    },
) {
    SubjectRow(
        state = item.toRowState(units, heading()),
        onClick = { onEvent(MapUiEvent.SubjectClicked(item.id)) },
        icon = SubjectIcons.painter(item.status.subject.iconKey),
    )
    item.status.position?.let {
        val accuracy = accuracyText(it.uncertainty, units)
        val direction = item.bearingDeg?.let { bearing -> compassText(bearing) }
        Text(
            if (direction == null) accuracy else stringResource(R.string.where, direction, accuracy),
            Modifier.padding(horizontal = Spacing.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Explains the permission before the question of the system. */
@Composable
internal fun LocationCard(
    onAllow: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
) = FloatingCard(
    modifier,
    actions = {
        TextButton(onDecline, Modifier.heightIn(min = TouchTarget.Critical)) {
            Text(stringResource(R.string.location_not_now))
        }
        ActionButtonLarge(stringResource(R.string.location_allow), onAllow)
    },
) {
    Text(
        stringResource(R.string.location_title),
        Modifier
            .padding(start = Spacing.Medium, end = Spacing.Medium, top = Spacing.Medium)
            .semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    Text(stringResource(R.string.location_text), Modifier.padding(horizontal = Spacing.Medium))
}

/** With a large font the text may not fit: then it scrolls, and the actions stay in sight. */
@Composable
private fun FloatingCard(
    modifier: Modifier,
    actions: @Composable () -> Unit,
    content: @Composable () -> Unit,
) = Card(
    modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface),
    elevation = CardDefaults.cardElevation(Spacing.XSmall),
) {
    Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        Arrangement.spacedBy(Spacing.Small),
    ) { content() }
    Actions(actions)
}

@Composable
private fun Actions(buttons: @Composable () -> Unit) =
    FlowRow(
        Modifier.fillMaxWidth().padding(Spacing.Small),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small, Alignment.End),
    ) {
        buttons()
    }

@Composable
internal fun accuracyText(
    uncertainty: PositionUncertainty,
    units: Units,
): String =
    when (uncertainty) {
        is PositionUncertainty.Known -> {
            stringResource(R.string.accuracy_known, distanceText(uncertainty.radiusM, units))
        }

        is PositionUncertainty.Unknown -> {
            stringResource(R.string.accuracy_unknown)
        }
    }
