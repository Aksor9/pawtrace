package org.pawtrace.core.domain.ingestion

import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Packets stored a moment ago. The same one can arrive through several paths of the mesh, and this
 * finds the copies without asking the database, which has the last word.
 */
internal class DedupWindow {
    private data class Key(
        val node: NodeNum,
        val packetId: Long,
    )

    private class Seen(
        val at: Instant,
        val hopsAway: Int?,
    )

    /** In the order in which they arrived. */
    private val seen = LinkedHashMap<Key, Seen>()

    fun remember(fix: PositionFix) {
        val key = fix.key() ?: return
        seen.remove(key)
        seen[key] = Seen(fix.rxTime, fix.reception.hopsAway)
    }

    /** Whether [fix] is a copy of a packet that arrived less than [length] ago. */
    fun contains(
        fix: PositionFix,
        length: Duration,
    ): Boolean {
        val oldest = fix.rxTime - length
        seen.values.iterator().run { while (hasNext() && next().at < oldest) remove() }
        return fix.key() in seen
    }

    /** Whether [copy] came through a shorter path than the one remembered. */
    fun isCloser(copy: PositionFix): Boolean {
        val known = seen[copy.key()]?.hopsAway
        val hops = copy.reception.hopsAway
        return known != null && hops != null && hops < known
    }

    private fun PositionFix.key() = packetId?.let { Key(nodeNum, it) }
}
