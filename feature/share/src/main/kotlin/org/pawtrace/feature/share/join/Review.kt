package org.pawtrace.feature.share.join

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.Done
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SubjectAvatar
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.sharing.AnimalChange
import org.pawtrace.core.domain.sharing.AnimalReview
import org.pawtrace.core.domain.sharing.GroupReview
import org.pawtrace.feature.share.Busy
import org.pawtrace.feature.share.R
import org.pawtrace.feature.share.join.JoinGroupUiState.Review

/** RF-EXP-04: nothing changes before the user has seen it. */
@Composable
internal fun Review(
    state: Review,
    actions: JoinGroupActions,
) {
    val review = state.review
    Text(review.content.channel.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
    Channel(review)
    if (review.isNetworkChanged) Notice(stringResource(R.string.join_group_other_radio))
    Text(
        stringResource(R.string.join_group_animals),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    if (review.animals.isEmpty()) Text(stringResource(R.string.join_group_no_animals))
    review.animals.forEach { Animal(it) }
    if (state.isSaving) Busy(stringResource(R.string.join_group_saving))
    state.error?.let { error -> Problem(error) { actions.onEvent(JoinGroupUiEvent.JoinClicked) } }
    if (review.isEmpty) {
        Done(stringResource(R.string.join_group_nothing))
        ActionButtonLarge(stringResource(R.string.join_group_finish), actions.links.onBack, Modifier.fillMaxWidth())
    } else {
        ActionButtonLarge(
            stringResource(if (review.hasChannel) R.string.join_group_update else R.string.join_group_join),
            { actions.onEvent(JoinGroupUiEvent.JoinClicked) },
            Modifier.fillMaxWidth(),
            enabled = !state.isSaving,
        )
    }
}

@Composable
private fun Channel(review: GroupReview) {
    val replaced = review.replacedChannel
    when {
        review.hasChannel -> Text(stringResource(R.string.join_group_same_channel))
        replaced == null -> Text(stringResource(R.string.join_group_new_channel))
        else -> Notice(stringResource(R.string.join_group_replaces, replaced))
    }
}

@Composable
private fun Animal(animal: AnimalReview) =
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        Arrangement.spacedBy(Spacing.Medium),
        Alignment.CenterVertically,
    ) {
        val shared = animal.shared
        SubjectAvatar(shared.name, Color(shared.color.value), icon = SubjectIcons.painter(shared.iconKey))
        Column(Modifier.weight(1f)) {
            Text(shared.name, style = MaterialTheme.typography.titleMedium)
            val current = animal.current
            when {
                current == null -> Detail(R.string.join_group_animal_new)
                animal.isEmpty -> Detail(R.string.join_group_animal_same)
                else -> animal.changes.forEach { Detail(it.text, current.name) }
            }
            animal.collar?.let { Detail(R.string.join_group_animal_of, it.owner.name.long) }
            animal.leftWithoutCollar?.let { Notice(stringResource(R.string.join_group_loses_collar, it.name)) }
        }
    }

@Composable
private fun Detail(
    @StringRes text: Int,
    vararg arguments: Any,
) = Text(stringResource(text, *arguments), color = MaterialTheme.colorScheme.onSurfaceVariant)

private val AnimalChange.text: Int
    get() =
        when (this) {
            AnimalChange.NAME -> R.string.join_group_animal_name
            AnimalChange.SPECIES -> R.string.join_group_animal_species
            AnimalChange.LOOK -> R.string.join_group_animal_look
            AnimalChange.COLLAR -> R.string.join_group_animal_collar
            AnimalChange.OWNER -> R.string.join_group_animal_owner
        }
