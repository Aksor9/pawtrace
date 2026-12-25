package org.pawtrace.core.domain.nodes

import org.pawtrace.core.model.Node
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Subject

/** An animal that can wear a node, with the one that it would leave. */
public data class Candidate(
    public val subject: Subject,
    public val current: KnownNode? = null,
)

/** A node with what helps the user to tell which one it is. */
public data class KnownNode(
    public val node: Node,
    /** Who wears it now. */
    public val wearer: Subject? = null,
    /** The last one that the node sent, whoever wore it then. */
    public val position: PositionFix? = null,
    /** It is the one that the phone is connected to. */
    public val isGateway: Boolean = false,
    /** Its key has changed since it is on [wearer], and the user has not said yet that it is the same node. */
    public val isSuspect: Boolean = false,
    /** Whoever comes near can connect to it by Bluetooth, as far as the phone knows (REV-10). */
    public val isOpen: Boolean = false,
)
