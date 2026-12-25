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
            combine(nodes.nodes, nodes.bluetooth, ::Pair),
            nodes.assignments,
            subjects.subjects,
            positions.latestByNode,
            gateway.connectionState.map { (it as? ConnectionState.Ready)?.gateway }.distinctUntilChanged(),
        ) { (all, bluetooth), assignments, subjects, latest, connected ->
            val subjectsById = subjects.associateBy { it.id }
            val active = assignments.filter { it.isActive }.associateBy { it.nodeNum }
            all.map { node ->
                val assignment = active[node.num]
                val isGateway = node.num == connected?.nodeNum
                val access = if (isGateway) connected.bluetooth else bluetooth[node.num]
                KnownNode(
                    node,
                    wearer = assignment?.let { subjectsById[it.subjectId] },
                    position = latest[node.num],
                    isGateway = isGateway,
                    isSuspect = assignment?.isSuspect == true,
                    isOpen = access?.isOpen == true,
                )
            }
        }

    /** Every animal that is not archived, by name. */
    public val candidates: Flow<List<Candidate>> =
        combine(this.nodes, subjects.subjects) { all, subjects ->
            val worn = all.associateBy { it.wearer?.id }
            subjects.filterNot { it.archived }.map { Candidate(it, worn[it.id]) }
        }
}
