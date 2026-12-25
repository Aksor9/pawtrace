package org.pawtrace.core.domain.mesh

import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey

/** What a node needs to know about another one to talk only to it. */
public data class NodeContact(
    public val node: NodeNum,
    public val name: NodeName,
    public val publicKey: PublicKey,
)

/** What a node calls itself. */
public data class NodeName(
    public val long: String,
    /** For the small screens. */
    public val short: String,
)
