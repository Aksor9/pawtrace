package org.pawtrace.feature.subjects.archive

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.EmptyState
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.subjects.R
import org.pawtrace.feature.subjects.nodes.WearerAvatar

/** @param onOpen opens an animal, to see it or to restore it. */
@Composable
fun ArchiveRoute(
    onOpen: (SubjectId) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ArchiveViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ArchiveScreen(state, onOpen, onBack, modifier)
}

@Composable
internal fun ArchiveScreen(
    state: ArchiveUiState,
    onOpen: (SubjectId) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.archive_list), onBack = onBack)
    when {
        state.isLoading -> {
            SkeletonList()
        }

        state.subjects.isEmpty() -> {
            EmptyState(
                stringResource(R.string.archive_none),
                stringResource(R.string.archive_none_text),
                Modifier.verticalScroll(rememberScrollState()),
            )
        }

        else -> {
            LazyColumn(Modifier.fillMaxWidth()) {
                items(state.subjects, key = { it.id.value }) { subject -> Row(subject) { onOpen(subject.id) } }
            }
        }
    }
}

@Composable
private fun Row(
    subject: Subject,
    onClick: () -> Unit,
) = ListItem(
    onClick = onClick,
    leadingContent = { WearerAvatar(subject) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
) { Text(subject.name) }
