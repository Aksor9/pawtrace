package org.pawtrace.feature.map.places

import androidx.lifecycle.SavedStateHandle
import org.pawtrace.core.domain.place.MarkerDraft
import org.pawtrace.core.domain.place.PlaceDraft
import org.pawtrace.core.domain.place.ZoneDraft
import org.pawtrace.core.domain.place.ZoneKind
import org.pawtrace.core.model.LatLonE7

/** It is where the map looks. A polygon has its own corners, wherever the map looks. */
internal val PlaceDraft.isInTheMiddle: Boolean get() = (this as? ZoneDraft)?.kind != ZoneKind.POLYGON

internal fun PlaceDraft.after(change: EditPlaceUiEvent.Change): PlaceDraft =
    when (this) {
        is ZoneDraft -> after(change)
        is MarkerDraft -> after(change)
    }

private fun ZoneDraft.after(change: EditPlaceUiEvent.Change): ZoneDraft =
    when (change) {
        is EditPlaceUiEvent.NameChanged -> copy(name = change.name)
        is EditPlaceUiEvent.KindChosen -> copy(kind = change.kind)
        is EditPlaceUiEvent.RadiusChanged -> copy(radiusM = change.radiusM)
        is EditPlaceUiEvent.CornerAdded -> withCorner(change.position)
        is EditPlaceUiEvent.CornerRemoved -> withoutLastCorner()
        is EditPlaceUiEvent.IconChosen -> this
    }

private fun MarkerDraft.after(change: EditPlaceUiEvent.Change): MarkerDraft =
    when (change) {
        is EditPlaceUiEvent.NameChanged -> copy(name = change.name)
        is EditPlaceUiEvent.IconChosen -> copy(iconKey = change.key)
        else -> this
    }

/** In a few numbers, because Android limits how much a screen can keep and a zone can have many corners. */
internal fun SavedStateHandle.write(draft: PlaceDraft) {
    set(NAME, draft.name)
    when (draft) {
        is ZoneDraft -> {
            set(KIND, draft.kind)
            set(RADIUS, draft.radiusM)
            set(CORNERS, draft.corners.flatMap { listOf(it.latE7, it.lonE7) }.toIntArray())
        }

        is MarkerDraft -> {
            set(ICON, draft.iconKey)
        }
    }
}

/** What the user had changed of the [draft] before the death of the process. */
internal fun SavedStateHandle.readOver(draft: PlaceDraft): PlaceDraft {
    val name = get<String>(NAME) ?: return draft
    return when (draft) {
        is ZoneDraft -> {
            draft.copy(
                name = name,
                kind = get<ZoneKind>(KIND) ?: draft.kind,
                radiusM = get<Int>(RADIUS) ?: draft.radiusM,
                corners = get<IntArray>(CORNERS)?.toCorners() ?: draft.corners,
            )
        }

        is MarkerDraft -> {
            draft.copy(name = name, iconKey = get<String>(ICON) ?: draft.iconKey)
        }
    }
}

private fun IntArray.toCorners() = List(size / 2) { LatLonE7(this[2 * it], this[2 * it + 1]) }

private const val NAME = "name"
private const val KIND = "kind"
private const val RADIUS = "radius"
private const val CORNERS = "corners"
private const val ICON = "icon"
