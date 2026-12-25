package org.pawtrace.feature.outings

import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId

/** Where the list of outings leads. */
class OutingsLinks(
    val onNew: () -> Unit,
    val onOpen: (OutingId) -> Unit,
    val onShowMap: () -> Unit,
)

/** Where an outing leads. */
class SummaryLinks(
    val onClose: () -> Unit,
    /** To the way of an animal, or to that of the user with `null`. */
    val onWalk: (SubjectId?) -> Unit,
    val onEdit: () -> Unit,
    /** Takes the positions of the outing to a file. */
    val onExport: () -> Unit,
    /** To an image that sums it up. */
    val onShare: () -> Unit,
)

/** Where the user can get what an outing needs. */
class NewOutingLinks(
    val onBack: () -> Unit,
    /** The outing is in progress. */
    val onStarted: () -> Unit,
    val onOpenGateways: () -> Unit,
    val onOpenMaps: () -> Unit,
    val onAddSubject: () -> Unit,
)
