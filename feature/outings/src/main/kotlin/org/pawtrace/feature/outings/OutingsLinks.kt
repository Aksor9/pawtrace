package org.pawtrace.feature.outings

import org.pawtrace.core.model.OutingId

/** Where the list of outings leads. */
class OutingsLinks(
    val onNew: () -> Unit,
    val onOpen: (OutingId) -> Unit,
    val onShowMap: () -> Unit,
)

/** Where an outing leads. */
class SummaryLinks(
    val onClose: () -> Unit,
    val onEdit: () -> Unit,
    /** Takes the positions of the outing to a file. */
    val onExport: () -> Unit,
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
