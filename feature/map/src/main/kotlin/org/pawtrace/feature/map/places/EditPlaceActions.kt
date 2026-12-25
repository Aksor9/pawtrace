package org.pawtrace.feature.map.places

/** What the user can do in an editor. */
internal class EditPlaceActions(
    val onEvent: (EditPlaceUiEvent) -> Unit,
    val onBack: () -> Unit = {},
    val onDelete: () -> Unit = {},
)
