package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeAssignment
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

/** Nodes heard in the mesh, and which subject wears each one. */
public interface NodeRepository {
    /** Every known node, hidden ones included, sorted by number. */
    public val nodes: Flow<List<Node>>

    /** Current and past assignments, oldest first. */
    public val assignments: Flow<List<NodeAssignment>>

    /** Adds the node, or completes what is known about it as [Node.updatedWith] does. */
    public suspend fun update(node: Node): AppResult<Unit>

    /** Fails with [AppError.NotFound] if the node was never heard. */
    public suspend fun setHidden(
        num: NodeNum,
        hidden: Boolean,
    ): AppResult<Unit>

    /**
     * Puts a node on a subject. A subject wears one node and a node is on one subject, so whatever
     * assignment either of them had ends at the same instant. Repeating an assignment changes nothing.
     * Fails with [AppError.NotFound] if the node or the subject does not exist.
     */
    public suspend fun assign(
        subjectId: SubjectId,
        num: NodeNum,
        at: Instant,
    ): AppResult<Unit>

    /** Ends the assignment of the node, or fails with [AppError.NotFound] if it has none. */
    public suspend fun unassign(
        num: NodeNum,
        at: Instant,
    ): AppResult<Unit>

    /**
     * Deletes every position without a subject that arrived before [before], and the nodes last heard before
     * then or never. It keeps those that a subject wears or has worn, those that the user has hidden, because
     * they would come back, and those in [kept].
     */
    public suspend fun forgetUnassigned(
        before: Instant,
        kept: Set<NodeNum>,
    ): AppResult<Unit>

    /**
     * The user says that a node with a new key is still the same one. From then on its positions are those
     * of its subject again, and so is the one that arrived while the user was deciding.
     */
    public suspend fun trustNewKey(
        num: NodeNum,
        at: Instant,
    ): AppResult<Unit>

    /** The subject that wears this node now, unless the key of the node has changed (SDD §15.2). */
    public suspend fun subjectOf(num: NodeNum): SubjectId?
}
