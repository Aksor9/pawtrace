package org.pawtrace.feature.map.animal

import org.pawtrace.core.model.OutingId

/** Where the sheet of an animal leads. */
class AnimalLinks(
    /** Takes the user to the animal. */
    val onNavigate: () -> Unit,
    val onOpenOuting: (OutingId) -> Unit,
    val onClose: () -> Unit,
)
