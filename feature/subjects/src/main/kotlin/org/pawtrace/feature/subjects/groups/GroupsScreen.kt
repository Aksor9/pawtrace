package org.pawtrace.feature.subjects.groups

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.feature.subjects.R
import org.pawtrace.core.designsystem.R as DesignR

@Composable
fun GroupsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GroupsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // It is null inside for a new group.
    var editing by remember { mutableStateOf<Editing?>(null) }
    GroupsScreen(state, viewModel::onEvent, { editing = Editing(it) }, onBack, modifier)
    editing?.let { GroupDialog(it.group, state.subjects, viewModel::onEvent) { editing = null } }
}

private class Editing(
    val group: SubjectGroup?,
)

/** @param onEdit opens a group, or a new one if there is none. */
@Composable
internal fun GroupsScreen(
    state: GroupsUiState,
    onEvent: (GroupsUiEvent) -> Unit,
    onEdit: (SubjectGroup?) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.groups), onBack = onBack)
    state.error?.let {
        Box(Modifier.padding(Spacing.Medium)) { Problem(it) { onEvent(GroupsUiEvent.Retried) } }
    }
    Box(Modifier.weight(1f)) {
        when {
            state.isLoading -> SkeletonList()
            state.groups.isEmpty() -> NoGroups()
            else -> Groups(state, onEdit)
        }
    }
    if (!state.isLoading) {
        ActionButtonLarge(
            stringResource(R.string.groups_add),
            { onEdit(null) },
            Modifier.fillMaxWidth().padding(Spacing.Medium),
            icon = painterResource(DesignR.drawable.ic_add),
        )
    }
}

@Composable
private fun NoGroups() =
    EmptyState(
        stringResource(R.string.groups_none),
        stringResource(R.string.groups_none_text),
        Modifier.verticalScroll(rememberScrollState()),
    )

@Composable
private fun Groups(
    state: GroupsUiState,
    onEdit: (SubjectGroup) -> Unit,
) = LazyColumn(Modifier.fillMaxWidth()) {
    items(state.groups, key = { it.id.value }) { group ->
        ListItem(
            onClick = { onEdit(group) },
            supportingContent = {
                val names = state.namesIn(group).joinToString()
                Text(
                    names.ifEmpty { stringResource(R.string.group_empty) },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        ) { Text(group.name) }
    }
}
