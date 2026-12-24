package org.pawtrace.feature.subjects.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.subjects.R
import org.pawtrace.core.designsystem.R as DesignR

/**
 * @param onOpen opens an animal, or a new one if there is no identifier.
 * @param onOpenNodes opens the nodes that they can wear.
 */
@Composable
fun SubjectsRoute(
    onOpen: (SubjectId?) -> Unit,
    onOpenNodes: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SubjectsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SubjectsScreen(state, onOpen, onOpenNodes, modifier)
}

@Composable
internal fun SubjectsScreen(
    state: SubjectsUiState,
    onOpen: (SubjectId?) -> Unit,
    onOpenNodes: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.subjects_title)) {
        TextButton(onOpenNodes, Modifier.heightIn(min = TouchTarget.Minimum)) { Text(stringResource(R.string.nodes)) }
    }
    Box(Modifier.weight(1f)) {
        when {
            state.isLoading -> SkeletonList()
            state.subjects.isEmpty() -> NoSubjects()
            else -> Subjects(state.subjects, onOpen)
        }
    }
    if (!state.isLoading) {
        ActionButtonLarge(
            stringResource(R.string.add),
            { onOpen(null) },
            Modifier.fillMaxWidth().padding(Spacing.Medium),
            icon = painterResource(DesignR.drawable.ic_add),
        )
    }
}

@Composable
private fun NoSubjects() =
    EmptyState(
        stringResource(R.string.subjects_none),
        stringResource(R.string.subjects_none_text),
        Modifier.verticalScroll(rememberScrollState()),
    )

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
    )
