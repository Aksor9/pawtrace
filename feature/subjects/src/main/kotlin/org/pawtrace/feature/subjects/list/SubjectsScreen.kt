package org.pawtrace.feature.subjects.list

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.component.SubjectRow
import org.pawtrace.core.designsystem.component.SubjectRowState
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.subjects.R
import org.pawtrace.core.designsystem.R as DesignR

@Composable
fun SubjectsRoute(
    links: SubjectsLinks,
    modifier: Modifier = Modifier,
    viewModel: SubjectsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SubjectsScreen(state, viewModel::onGroupClick, links, modifier)
}

@Composable
internal fun SubjectsScreen(
    state: SubjectsUiState,
    onGroupClick: (GroupId) -> Unit,
    links: SubjectsLinks,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.subjects_title)) { LinksMenu(links) }
    if (state.groups.isNotEmpty()) GroupFilter(state, onGroupClick)
    Box(Modifier.weight(1f)) {
        when {
            state.isLoading -> SkeletonList()
            state.subjects.isNotEmpty() -> Subjects(state.subjects, links.onOpen)
            state.group != null -> Nothing(R.string.group_empty, R.string.group_empty_text)
            else -> Nothing(R.string.subjects_none, R.string.subjects_none_text)
        }
    }
    if (!state.isLoading) {
        ActionButtonLarge(
            stringResource(R.string.add),
            { links.onOpen(null) },
            Modifier.fillMaxWidth().padding(Spacing.Medium),
            icon = painterResource(DesignR.drawable.ic_add),
        )
    }
}

@Composable
private fun LinksMenu(links: SubjectsLinks) =
    Box {
        var isOpen by remember { mutableStateOf(false) }
        IconButton({ isOpen = true }) {
            Icon(painterResource(DesignR.drawable.ic_options), stringResource(R.string.options))
        }
        DropdownMenu(isOpen, { isOpen = false }) {
            val places =
                listOf(
                    R.string.nodes to links.onOpenNodes,
                    R.string.groups to links.onOpenGroups,
                    R.string.archive_list to links.onOpenArchive,
                )
            places.forEach { (text, open) ->
                DropdownMenuItem(
                    text = { Text(stringResource(text)) },
                    onClick = {
                        isOpen = false
                        open()
                    },
                )
            }
        }
    }

@Composable
private fun GroupFilter(
    state: SubjectsUiState,
    onClick: (GroupId) -> Unit,
) = Row(
    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.Medium),
    Arrangement.spacedBy(Spacing.Small),
) {
    state.groups.forEach { group ->
        FilterChip(
            selected = group.id == state.group,
            onClick = { onClick(group.id) },
            label = { Text(group.name) },
            modifier = Modifier.heightIn(min = TouchTarget.Minimum),
        )
    }
}

@Composable
private fun Nothing(
    @StringRes title: Int,
    @StringRes text: Int,
) = EmptyState(stringResource(title), stringResource(text), Modifier.verticalScroll(rememberScrollState()))

@Composable
private fun Subjects(
    subjects: List<SubjectStatus>,
    onOpen: (SubjectId?) -> Unit,
) = LazyColumn(Modifier.fillMaxWidth()) {
    items(subjects, key = { it.subject.id.value }) { status ->
        SubjectRow(
            status.toRowState(),
            onClick = { onOpen(status.subject.id) },
            icon = SubjectIcons.painter(status.subject.iconKey),
        )
    }
}

/** Without the distance, which needs the location of the user and belongs to the map. */
private fun SubjectStatus.toRowState() =
    SubjectRowState(
        name = subject.name,
        color = Color(subject.color.value),
        freshness = freshness,
        age = position?.age,
        batteryPct = battery?.percent,
        isBatteryLow = battery?.isLow == true,
        photoUri = subject.photoUri,
        isTrackerSuspect = isTrackerSuspect,
        intervals = intervals,
    )
