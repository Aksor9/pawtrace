package org.pawtrace.core.domain.interval

import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import org.pawtrace.core.domain.device.Notifier
import org.pawtrace.core.domain.device.OutOfSyncNotification
import org.pawtrace.core.domain.repository.IntervalRepository
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.tracking.AnimalRecords

/** Tells the user which collars can still be fast although nobody wants it (SDD §9.8). */
public class OutOfSyncWatch(
    private val intervals: IntervalRepository,
    private val animals: AnimalRecords,
    private val nodes: NodeRepository,
    private val notifier: Notifier,
) {
    /** Works while it is not cancelled, and what it has shown stays on screen. */
    public suspend fun run() {
        var shown = emptySet<OutOfSyncNotification>()
        combine(intervals.states, animals.all, nodes.nodes) { states, animals, nodes ->
            states
                .filter { it.isOutOfSync }
                .map { state ->
                    val animal = animals.find { it.tracker?.num == state.node }?.subject
                    val collar = nodes.find { it.num == state.node }
                    OutOfSyncNotification(state.node, animal?.id, animal?.name ?: collar?.longName)
                }.toSet()
        }.distinctUntilChanged().collect { current ->
            val solved = shown.map { it.collar } - current.map { it.collar }.toSet()
            solved.forEach { notifier.cancelOutOfSync(it) }
            (current - shown).forEach { notifier.showOutOfSync(it) }
            shown = current
        }
    }
}
