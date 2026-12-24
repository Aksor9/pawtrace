package org.pawtrace.core.domain.nodes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SubjectRepository

/** The nodes that the mesh has brought, and who wears each one (RF-NOD-01). */
public class NodeDirectory(
    nodes: NodeRepository,
    subjects: SubjectRepository,
    positions: PositionRepository,
    gateway: MeshGateway,
) {
    /** All of them, also those that the user has hidden. */
    public val nodes: Flow<List<KnownNode>> =
        combine(
            nodes.nodes,
            nodes.assignments,
            subjects.subjects,
            positions.latestByNode,
            gateway.connectionState.map { (it as? ConnectionState.Ready)?.gateway?.nodeNum }.distinctUntilChanged(),
        ) { all, assignments, subjects, latest, connected ->
            val subjectsById = subjects.associateBy { it.id }
            val wearers = assignments.filter { it.isActive }.associate { it.nodeNum to subjectsById[it.subjectId] }
            all.map { KnownNode(it, wearers[it.num], latest[it.num], isGateway = it.num == connected) }
        }
}
