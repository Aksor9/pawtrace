package org.pawtrace.feature.map

import org.pawtrace.core.model.SubjectId

/** How the map talks with the rest of the app. */
class MapLinks(
    /** Opens what the user can do about the connection, if there is anything. */
    val onConnectionClick: (() -> Unit)?,
    /** Opens the sheet of an animal. */
    val onOpenAnimal: (SubjectId) -> Unit,
    /** Takes the user to an animal. */
    val onNavigate: (SubjectId) -> Unit,
    /** Opens the form of a new animal. */
    val onAddSubject: () -> Unit,
    /** Opens the active outing. */
    val onOutingClick: () -> Unit,
    /** Opens what to look at before leaving. */
    val onNewOuting: () -> Unit,
    /** Opens the zones and the markers. */
    val onOpenPlaces: () -> Unit,
    /** Opens the measure of a distance. */
    val onMeasure: () -> Unit,
    /** The map does it, and then says it. */
    val request: MapRequest? = null,
    val onRequestDone: () -> Unit = {},
)

/** What something from outside the map, such as a notification, wants from it. */
data class MapRequest(
    /** Where to go. */
    val subject: SubjectId,
    /** Whether to turn on its search too. */
    val isSearch: Boolean = false,
)
