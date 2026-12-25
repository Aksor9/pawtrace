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
    /** The map goes there, and then says it. */
    val subjectToShow: SubjectId? = null,
    val onSubjectShown: () -> Unit = {},
)
