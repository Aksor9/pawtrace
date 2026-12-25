package org.pawtrace.core.domain.mesh

import org.pawtrace.core.domain.repository.Secret

/** A channel of a node. Those that have the same name and the same key talk to each other. */
public data class NodeChannel(
    public val name: String,
    /** Whoever has it can read everything that is said in the channel. */
    public val key: Secret,
    /** The key is the one that everyone knows, or there is none. */
    public val isPublic: Boolean,
    /** How much of each coordinate the channel carries: 0 is no position, and 32 is all of it. */
    public val positionPrecisionBits: Int,
)
