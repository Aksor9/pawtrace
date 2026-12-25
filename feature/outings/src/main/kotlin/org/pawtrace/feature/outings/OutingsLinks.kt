package org.pawtrace.feature.outings

import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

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
    /** To see it again, as it happened. */
    val onReplay: () -> Unit,
    val onEdit: () -> Unit,
    /** Takes the positions of the outing to a file. */
    val onExport: () -> Unit,
    /** To an image that sums it up. */
    val onShare: () -> Unit,
    /** To how far each collar was heard. */
    val onRange: () -> Unit,
)

/** Where an outing that is seen again leads. */
class ReplayLinks(
    val onClose: () -> Unit,
    /** Takes the positions of a part of the outing to a file, or all of them with `null`. */
    val onExport: (part: ClosedRange<Instant>?) -> Unit,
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
