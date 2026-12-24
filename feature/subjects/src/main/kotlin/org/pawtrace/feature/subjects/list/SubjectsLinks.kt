package org.pawtrace.feature.subjects.list

import org.pawtrace.core.model.SubjectId

/** Where the list of animals leads. */
class SubjectsLinks(
    /** Opens an animal, or a new one if there is no identifier. */
    val onOpen: (SubjectId?) -> Unit,
    /** Opens the nodes that they can wear. */
    val onOpenNodes: () -> Unit,
    val onOpenGroups: () -> Unit,
    val onOpenArchive: () -> Unit,
)
