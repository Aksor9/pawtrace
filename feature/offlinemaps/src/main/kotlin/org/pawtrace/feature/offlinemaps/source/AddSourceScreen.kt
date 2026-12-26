package org.pawtrace.feature.offlinemaps.source

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.OneOf
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.component.Warning
import org.pawtrace.core.designsystem.component.WholeNumberSlider
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.map.MapSourceDraft
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.TileFormat
import org.pawtrace.feature.offlinemaps.R
import org.pawtrace.feature.offlinemaps.label

/** @param onClose goes back, after saving or without it. */
@Composable
fun AddSourceRoute(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AddSourceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(viewModel) { viewModel.done.collect { close() } }
    AddSourceScreen(state, viewModel::onEvent, onClose, modifier)
}

@Composable
internal fun AddSourceScreen(
    state: AddSourceUiState,
    onEvent: (AddSourceUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    TitleBar(stringResource(R.string.source_title), onBack = onBack)
    val draft = state.draft
    if (draft == null) {
        SkeletonList()
        return@Column
    }
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Spacing.Medium),
        Arrangement.spacedBy(Spacing.Medium),
    ) {
        state.error?.let { Warning(stringResource(it.message)) }
        Text(stringResource(R.string.source_text))
        Fields(draft, state.problems) { onEvent(AddSourceUiEvent.Changed(it)) }
    }
    ActionButtonLarge(
        stringResource(R.string.source_add),
        { onEvent(AddSourceUiEvent.SaveClicked) },
        Modifier.fillMaxWidth().padding(Spacing.Medium),
    )
}

@Composable
private fun Fields(
    draft: MapSourceDraft,
    problems: Set<MapSourceDraft.Problem>,
    onChange: (MapSourceDraft) -> Unit,
) {
    val hasNoName = MapSourceDraft.Problem.NO_NAME in problems
    Field(draft.name, R.string.maps_name, if (hasNoName) R.string.source_name_missing else null, hasNoName) {
        onChange(draft.copy(name = it))
    }
    val isWrong = MapSourceDraft.Problem.WRONG_ADDRESS in problems
    val addressHelp = if (isWrong) R.string.source_address_wrong else R.string.source_address_help
    Field(draft.address, R.string.source_address, addressHelp, isWrong, KeyboardType.Uri) {
        onChange(draft.copy(address = it))
    }
    Choice(R.string.source_kind) {
        OneOf(draft.kinds, draft.kind, { stringResource(it.label) }, { onChange(draft.copy(chosenKind = it)) })
        Help(draft.kind.help)
    }
    if (draft.isTileServer) {
        Choice(R.string.source_format) {
            OneOf(TileFormat.entries, draft.format, { it.name }, { onChange(draft.copy(chosenFormat = it)) })
        }
    }
    Choice(R.string.source_zoom) {
        val text = draft.maxZoom.toString()
        Text(text)
        WholeNumberSlider(
            value = draft.maxZoom,
            range = Defaults.MAPS_OWN_SOURCE_MAX_ZOOM.range,
            name = stringResource(R.string.source_zoom),
            text = text,
            onChange = { onChange(draft.copy(maxZoom = it)) },
        )
    }
    val hasNoThanks = MapSourceDraft.Problem.NO_ATTRIBUTION in problems
    Field(draft.attribution, R.string.source_attribution, R.string.source_attribution_help, hasNoThanks) {
        onChange(draft.copy(attribution = it))
    }
    Terms(draft.areTermsAccepted, isMissing = MapSourceDraft.Problem.TERMS_NOT_ACCEPTED in problems) {
        onChange(draft.copy(areTermsAccepted = it))
    }
}

@Composable
private fun Field(
    value: String,
    @StringRes label: Int,
    @StringRes help: Int?,
    isWrong: Boolean,
    keyboard: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) = OutlinedTextField(
    value,
    onChange,
    Modifier.fillMaxWidth(),
    label = { Text(stringResource(label)) },
    supportingText = help?.let { { Text(stringResource(it)) } },
    isError = isWrong,
    keyboardOptions = KeyboardOptions(keyboardType = keyboard),
)

@Composable
private fun Choice(
    @StringRes title: Int,
    content: @Composable () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    content()
}

@Composable
private fun Help(
    @StringRes text: Int,
) = Text(
    stringResource(text),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.bodyMedium,
)

/** The app can not read the terms, so the user says it. */
@Composable
private fun Terms(
    areAccepted: Boolean,
    isMissing: Boolean,
    onChange: (Boolean) -> Unit,
) = Column {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget.Critical)
            .toggleable(areAccepted, role = Role.Checkbox, onValueChange = onChange),
        Arrangement.spacedBy(Spacing.Medium),
        Alignment.CenterVertically,
    ) {
        Checkbox(areAccepted, onCheckedChange = null)
        Text(stringResource(R.string.source_terms))
    }
    if (isMissing) Text(stringResource(R.string.source_terms_missing), color = MaterialTheme.colorScheme.error)
}

@get:StringRes
private val MapSourceKind.help: Int
    get() =
        when (this) {
            MapSourceKind.VECTOR -> R.string.source_kind_vector_help
            MapSourceKind.RASTER -> R.string.source_kind_raster_help
            MapSourceKind.ELEVATION -> R.string.source_kind_elevation_help
        }
