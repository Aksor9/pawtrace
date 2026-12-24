package org.pawtrace.core.domain.ingestion

import kotlinx.coroutines.flow.first
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.SubjectId

/** The channel that the collars of the user share. */
public fun interface GroupChannel {
    /** Hash of the channel, or `null` while the user has not chosen one: then every channel is good. */
    public suspend fun hash(): Int?
}

/** Finds out whose position it is. */
public class PositionAttribution(
    private val nodes: NodeRepository,
    private val outings: OutingRepository,
    private val groupChannel: GroupChannel,
) {
    /** Whether it arrived through a channel that is not that of the group (REV-16). */
    internal suspend fun isForeign(fix: PositionFix): Boolean {
        val own = groupChannel.hash()
        val hash = fix.channel?.hash
        return own != null && hash != null && hash != own
    }

    /** The position with its subject and, if the subject takes part in the active one, its outing. */
    internal suspend fun attribute(fix: PositionFix): PositionFix {
        val subject = subjectOf(fix) ?: return fix.copy(subjectId = null, outingId = null)
        val outing = outings.active.first()?.takeIf { subject in it.subjects && fix.fixTime >= it.startedAt }
        return fix.copy(subjectId = subject, outingId = outing?.id)
    }

    private suspend fun subjectOf(fix: PositionFix): SubjectId? =
        when (fix.source) {
            PositionSource.RADIO, PositionSource.SIMULATED -> {
                nodes.subjectOf(fix.nodeNum)
            }

            // An old position belongs to whoever wore the collar then, if the node is to be trusted.
            PositionSource.NODEDB -> {
                nodes.assignments
                    .first()
                    .find { assignment ->
                        val end = assignment.unassignedAt
                        assignment.nodeNum == fix.nodeNum &&
                            fix.fixTime >= assignment.assignedAt &&
                            (end == null || fix.fixTime < end)
                    }?.takeUnless { it.isSuspect }
                    ?.subjectId
            }
        }
}
