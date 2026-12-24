package org.pawtrace.core.meshsimulator

import org.pawtrace.core.domain.mesh.MeshEvent
import java.util.PriorityQueue
import kotlin.time.Duration

/** Something that the gateway notices at a moment of the simulation. */
internal data class Step(
    val at: Duration,
    val what: Happening,
)

internal sealed interface Happening {
    data class Received(
        val event: MeshEvent,
    ) : Happening

    data class Link(
        val up: Boolean,
    ) : Happening
}

/** Things to do, by time. Those at the same time keep the order in which they were added. */
internal class Agenda {
    private class Entry(
        val at: Duration,
        val order: Long,
        val action: () -> List<Happening>,
    )

    private val entries = PriorityQueue(compareBy<Entry>({ it.at }, { it.order }))
    private var added = 0L

    /** When the next thing happens, or `null` if nothing else will. */
    val nextAt: Duration? get() = entries.peek()?.at

    fun add(
        at: Duration,
        action: () -> List<Happening>,
    ) {
        entries += Entry(at, added++, action)
    }

    /** Makes the next thing happen. It can be something that nobody notices. */
    fun advance(): List<Step> {
        val entry = entries.poll() ?: return emptyList()
        return entry.action().map { Step(entry.at, it) }
    }
}
