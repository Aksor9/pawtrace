package org.pawtrace.feature.outings.replay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.FreshnessBadge
import org.pawtrace.core.designsystem.component.SubjectAvatar
import org.pawtrace.core.designsystem.component.WholeNumberSlider
import org.pawtrace.core.designsystem.format.ageText
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.feature.outings.R
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The time of then, and the bar to go to any other. */
@Composable
internal fun TimeBar(
    state: ReplayUiState.Content,
    onEvent: (ReplayUiEvent) -> Unit,
) = Column {
    val time = timeText(state.moment, state)
    val elapsed = stringResource(R.string.replay_elapsed, durationText(state.moment - state.whole.start))
    Text(time, style = MaterialTheme.typography.headlineMedium)
    Text(elapsed, color = MaterialTheme.colorScheme.onSurfaceVariant)
    WholeNumberSlider(
        value = (state.moment - state.part.start).inWholeSeconds.toInt(),
        range = 0..(state.part.endInclusive - state.part.start).inWholeSeconds.toInt().coerceAtLeast(1),
        name = stringResource(R.string.replay_moment),
        text = "$time, $elapsed",
        onChange = { onEvent(ReplayUiEvent.MomentChosen(state.part.start + it.seconds)) },
    )
}

@Composable
internal fun Player(
    state: ReplayUiState.Content,
    onEvent: (ReplayUiEvent) -> Unit,
) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    val (text, icon) =
        if (state.isPlaying) {
            R.string.replay_pause to R.drawable.ic_pause
        } else {
            R.string.replay_play to R.drawable.ic_play
        }
    ActionButtonLarge(stringResource(text), { onEvent(ReplayUiEvent.PlayClicked) }, icon = painterResource(icon))
    val speed = state.speed
    Smaller(R.string.replay_slower, speed.canBeSlower) { onEvent(ReplayUiEvent.SlowerClicked) }
    val times = stringResource(R.string.replay_speed_text, speed.times)
    Text(stringResource(R.string.replay_speed, speed.times), Modifier.semantics { contentDescription = times })
    Smaller(R.string.replay_faster, speed.canBeFaster) { onEvent(ReplayUiEvent.FasterClicked) }
}

/** Where an animal was then, and whether it is on the map. */
@Composable
internal fun AnimalRow(
    animal: ReplayAnimal,
    units: Units,
    onToggle: () -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .toggleable(animal.isShown, role = Role.Checkbox) { onToggle() }
        .heightIn(min = TouchTarget.Critical)
        .padding(vertical = Spacing.Small),
    horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
    verticalAlignment = Alignment.CenterVertically,
) {
    val subject = animal.subject
    Checkbox(animal.isShown, onCheckedChange = null)
    SubjectAvatar(subject.name, Color(subject.color.value), photoUri = subject.photoUri)
    Column(Modifier.weight(1f)) {
        Text(subject.name, style = MaterialTheme.typography.titleMedium)
        val place = animal.place
        if (place == null) {
            Text(stringResource(R.string.replay_not_yet))
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
                FreshnessBadge(place.freshness)
                Text(ageText(place.age))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.Medium)) {
                Detail(stringResource(R.string.replay_covered, distanceText(place.point.distanceM, units)))
                animal.fromUserM?.let { Detail(stringResource(R.string.replay_away, distanceText(it, units))) }
            }
        }
    }
}

@Composable
private fun Detail(text: String) =
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

/** Only what happened between two moments: on the map, in the bar and in the file. */
@Composable
internal fun PartOfIt(
    state: ReplayUiState.Content,
    onEvent: (ReplayUiEvent) -> Unit,
) = Column {
    val part = state.part
    Text(
        stringResource(R.string.replay_part),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    Text(
        if (state.isWhole) {
            stringResource(R.string.replay_part_hint)
        } else {
            stringResource(R.string.replay_part_of, timeText(part.start, state), timeText(part.endInclusive, state))
        },
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        val isInside = part.start < state.moment && state.moment < part.endInclusive
        Smaller(R.string.replay_from_here, isInside) { onEvent(ReplayUiEvent.FromHereClicked) }
        Smaller(R.string.replay_until_here, isInside) { onEvent(ReplayUiEvent.UntilHereClicked) }
        if (!state.isWhole) Smaller(R.string.replay_whole, isEnabled = true) { onEvent(ReplayUiEvent.WholeClicked) }
    }
}

@Composable
private fun Smaller(
    text: Int,
    isEnabled: Boolean,
    onClick: () -> Unit,
) = TextButton(onClick, Modifier.heightIn(min = TouchTarget.Minimum), isEnabled) { Text(stringResource(text)) }

/** With its day if it is not that of the start. */
@Composable
private fun timeText(
    at: Instant,
    state: ReplayUiState.Content,
): String = LocalContext.current.momentText(at, state.whole.start)
