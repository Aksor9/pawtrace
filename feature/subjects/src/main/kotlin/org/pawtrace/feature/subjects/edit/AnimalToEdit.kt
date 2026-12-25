package org.pawtrace.feature.subjects.edit

import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectId

/** The animal that the user wants to edit. */
data class AnimalToEdit(
    /** `null` for a new one. */
    val id: SubjectId?,
    /** What a new one already wears. */
    val collar: NodeNum? = null,
)
