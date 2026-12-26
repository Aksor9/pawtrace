package org.pawtrace.feature.map.places

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.NumberField
import org.pawtrace.core.designsystem.component.OneOf
import org.pawtrace.core.designsystem.component.PlaceIcons
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.designsystem.format.NumberInput
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.place.MarkerDraft
import org.pawtrace.core.domain.place.PlaceDraft
import org.pawtrace.core.domain.place.ZoneDraft
import org.pawtrace.core.domain.place.ZoneKind
import org.pawtrace.core.domain.place.ZoneProblem
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.geo.boundsAround
import org.pawtrace.core.mapui.camera.MapCameraState
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.feature.map.R
import org.pawtrace.core.designsystem.R as DesignR

/** The map is over the form, because where a place is matters more than how it is called. */
@Composable
internal fun EditPlaceScreen(
    kind: PlaceKind,
    state: EditPlaceUiState,
    camera: MapCameraState,
    placement: Placement,
    actions: EditPlaceActions,
    modifier: Modifier = Modifier,
) = Column(modifier.imePadding()) {
    val form = state as? EditPlaceUiState.Form
    TitleBar(stringResource(titleOf(kind, isNew = form?.isNew != false)), onBack = actions.onBack)
    if (form == null) {
        SkeletonList()
    } else {
        BoxWithConstraints(Modifier.weight(1f)) {
            val formHeight = maxHeight * MAX_FORM_FRACTION
            Column {
                PlaceMap(form, camera, placement, actions.onEvent, Modifier.weight(1f))
                Column(
                    Modifier.heightIn(max = formHeight).verticalScroll(rememberScrollState()).padding(Spacing.Medium),
                    Arrangement.spacedBy(Spacing.Small),
                ) { Form(form, camera, placement, actions) }
            }
        }
        val proposal = proposalFor(form.draft, form.around.zones.size + 1)
        val isPlaced = placement.isStarted || placement.isMoved
        ActionButtonLarge(
            stringResource(R.string.place_save),
            {
                val center = camera.viewport.center.takeIf { form.isNew || placement.isMoved }
                actions.onEvent(EditPlaceUiEvent.SaveClicked(center, proposal))
            },
            Modifier.fillMaxWidth().padding(Spacing.Medium),
            // A map of the whole world is not a place.
            enabled = isPlaced,
        )
    }
}

private fun titleOf(
    kind: PlaceKind,
    isNew: Boolean,
): Int =
    when (kind) {
        PlaceKind.ZONE -> if (isNew) R.string.zone_new else R.string.zone_edit
        PlaceKind.MARKER -> if (isNew) R.string.marker_new else R.string.marker_edit
    }

@Composable
private fun proposalFor(
    draft: PlaceDraft,
    number: Int,
): String =
    when (draft) {
        is ZoneDraft -> stringResource(R.string.zone_name_proposal, number)
        is MarkerDraft -> stringResource(PlaceIcons.of(draft.iconKey).label)
    }

@Composable
private fun ColumnScope.Form(
    form: EditPlaceUiState.Form,
    camera: MapCameraState,
    placement: Placement,
    actions: EditPlaceActions,
) {
    val goTo = { place: LatLonE7 ->
        placement.isMoved = true
        camera.centerOn(place)
    }
    form.error?.let { error -> Problem(error) { actions.onEvent(EditPlaceUiEvent.Retried) } }
    when (val draft = form.draft) {
        is ZoneDraft -> ZoneForm(draft, form, camera, actions.onEvent)
        is MarkerDraft -> MarkerForm(draft, actions.onEvent)
    }
    GoTo(form.around, goTo)
    OutlinedTextField(
        form.draft.name,
        { actions.onEvent(EditPlaceUiEvent.NameChanged(it)) },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.place_name)) },
        placeholder = { Text(proposalFor(form.draft, form.around.zones.size + 1)) },
        singleLine = true,
    )
    when {
        form.isNew -> {}

        form.isUsed -> {
            Text(stringResource(R.string.place_used))
        }

        else -> {
            TextButton(actions.onDelete, Modifier.heightIn(min = TouchTarget.Critical)) {
                Text(stringResource(R.string.place_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun MarkerForm(
    draft: MarkerDraft,
    onEvent: (EditPlaceUiEvent) -> Unit,
) {
    Text(stringResource(R.string.marker_help))
    OneOf(PlaceIcons.all, PlaceIcons.of(draft.iconKey), { stringResource(it.label) }) {
        onEvent(EditPlaceUiEvent.IconChosen(it.key))
    }
}

@Composable
private fun ZoneForm(
    draft: ZoneDraft,
    form: EditPlaceUiState.Form,
    camera: MapCameraState,
    onEvent: (EditPlaceUiEvent) -> Unit,
) {
    OneOf(ZoneKind.entries, draft.kind, { stringResource(it.label) }) { onEvent(EditPlaceUiEvent.KindChosen(it)) }
    if (draft.kind == ZoneKind.CIRCLE) {
        Text(stringResource(R.string.zone_circle_help))
        RadiusField(draft.radiusM, form.around.units, isWrong = form.problem == ZoneProblem.WRONG_RADIUS) {
            onEvent(EditPlaceUiEvent.RadiusChanged(it))
            if (Defaults.ALERT_ZONE_RADIUS_M.accepts(it)) {
                camera.show(boundsAround(camera.viewport.center, it.toDouble()))
            }
        }
    } else {
        Corners(draft, form.problem == ZoneProblem.FEW_CORNERS, { camera.viewport.center }, onEvent)
    }
}

private val ZoneKind.label: Int
    get() =
        when (this) {
            ZoneKind.CIRCLE -> R.string.zone_circle
            ZoneKind.POLYGON -> R.string.zone_polygon
        }

@Composable
private fun RadiusField(
    radiusM: Int,
    units: Units,
    isWrong: Boolean,
    onChange: (Int) -> Unit,
) {
    val input = NumberInput(Measure.DISTANCE, Defaults.ALERT_ZONE_RADIUS_M.range, units)
    var text by rememberSaveable { mutableStateOf(input.write(radiusM)) }
    Text(stringResource(R.string.zone_radius))
    NumberField(
        text,
        stringResource(input.unit),
        input.range,
        isWrong = isWrong || input.read(text) == null,
        Modifier.fillMaxWidth(),
    ) {
        text = it
        onChange(input.read(it) ?: NOT_VALID)
    }
}

@Composable
private fun Corners(
    draft: ZoneDraft,
    isWrong: Boolean,
    middle: () -> LatLonE7,
    onEvent: (EditPlaceUiEvent) -> Unit,
) {
    Text(stringResource(R.string.zone_polygon_help))
    val count = draft.corners.size
    if (count > 0) Text(pluralStringResource(R.plurals.zone_corners, count, count))
    if (isWrong) Text(stringResource(R.string.zone_few_corners), color = MaterialTheme.colorScheme.error)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        verticalArrangement = Arrangement.spacedBy(Spacing.Small),
    ) {
        val touchable = Modifier.heightIn(min = TouchTarget.Critical)
        FilledTonalButton({ onEvent(EditPlaceUiEvent.CornerAdded(middle())) }, touchable) {
            WithIcon(painterResource(DesignR.drawable.ic_add), stringResource(R.string.zone_add_corner))
        }
        OutlinedButton({ onEvent(EditPlaceUiEvent.CornerRemoved) }, touchable, enabled = count > 0) {
            WithIcon(painterResource(DesignR.drawable.ic_undo), stringResource(R.string.zone_remove_corner))
        }
    }
}

@Composable
private fun WithIcon(
    icon: Painter,
    text: String,
) {
    Icon(icon, contentDescription = null, Modifier.padding(end = Spacing.Small))
    Text(text)
}

/** The user and the markers, to put there the middle of the map. */
@Composable
internal fun GoTo(
    around: Around,
    onChoose: (LatLonE7) -> Unit,
) {
    if (around.user == null && around.markers.isEmpty()) return
    Text(stringResource(R.string.place_go_to))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        around.user?.let {
            Destination(stringResource(R.string.place_me), painterResource(DesignR.drawable.ic_locate)) { onChoose(it) }
        }
        around.markers.forEach { marker ->
            Destination(marker.name, PlaceIcons.painter(marker.iconKey)) { onChoose(marker.position) }
        }
    }
}

@Composable
private fun Destination(
    name: String,
    icon: Painter,
    onClick: () -> Unit,
) = AssistChip(
    onClick,
    label = { Text(name) },
    Modifier.heightIn(min = TouchTarget.Minimum),
    leadingIcon = { Icon(icon, contentDescription = null) },
)

/** No setting accepts it, so the zone can not be saved with it. */
private const val NOT_VALID = 0
private const val MAX_FORM_FRACTION = 0.5f
