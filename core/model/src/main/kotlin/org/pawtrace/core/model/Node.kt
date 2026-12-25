package org.pawtrace.core.model

import kotlin.time.Instant

/** Any Meshtastic device that the app has heard. Fields are `null` until a packet provides them. */
public data class Node(
    public val num: NodeNum,
    public val longName: String? = null,
    public val shortName: String? = null,
    /** Name of the Meshtastic hardware model, for example `TRACKER_T1000_E`. */
    public val hwModel: String? = null,
    public val role: String? = null,
    public val publicKey: PublicKey? = null,
    public val firmware: String? = null,
    public val lastHeardAt: Instant? = null,
    public val lastSnr: Float? = null,
    public val lastRssi: Int? = null,
    public val hopsAway: Int? = null,
    public val batteryPct: Int? = null,
    public val hidden: Boolean = false,
) {
    init {
        require(hopsAway == null || hopsAway >= 0) { "Negative hops" }
        require(batteryPct == null || batteryPct in PERCENT) { "Battery out of range" }
    }

    /** What people call it, or its number until it says its name. */
    public val displayName: String
        get() = listOf(longName, shortName).firstOrNull { !it.isNullOrBlank() } ?: num.userId

    /**
     * This node with whatever [news] knows about it. What a packet does not carry is kept, and so is
     * [hidden], which only the user changes.
     */
    public fun updatedWith(news: Node): Node {
        require(news.num == num) { "News about another node" }
        return Node(
            num = num,
            longName = news.longName ?: longName,
            shortName = news.shortName ?: shortName,
            hwModel = news.hwModel ?: hwModel,
            role = news.role ?: role,
            publicKey = news.publicKey ?: publicKey,
            firmware = news.firmware ?: firmware,
            lastHeardAt = listOfNotNull(news.lastHeardAt, lastHeardAt).maxOrNull(),
            lastSnr = news.lastSnr ?: lastSnr,
            lastRssi = news.lastRssi ?: lastRssi,
            hopsAway = news.hopsAway ?: hopsAway,
            batteryPct = news.batteryPct ?: batteryPct,
            hidden = hidden,
        )
    }
}

/** Public key of a node, as Base64. It is not a secret. */
@JvmInline
public value class PublicKey(
    public val base64: String,
) {
    init {
        require(base64.isNotBlank()) { "Blank key" }
    }
}

/** Which subject wore which node, and when. History survives a change of tracker (SDD §10.2). */
public data class NodeAssignment(
    public val subjectId: SubjectId,
    public val nodeNum: NodeNum,
    public val assignedAt: Instant,
    public val unassignedAt: Instant? = null,
    /** The key by which the user trusts the node. `null` until it says one: the first is the good one. */
    public val publicKey: PublicKey? = null,
    /** Another key that the node has said since, while the user does not accept it (SDD §15.2). */
    public val newKey: PublicKey? = null,
) {
    init {
        require(unassignedAt == null || unassignedAt >= assignedAt) { "Ends before it starts" }
        require(newKey == null || newKey != publicKey) { "Not a new key" }
    }

    public val isActive: Boolean
        get() = unassignedAt == null

    /** It could be another node that passes itself off as this one. */
    public val isSuspect: Boolean
        get() = newKey != null
}

/** Battery and channel use that a node reports about itself. */
public data class Telemetry(
    public val nodeNum: NodeNum,
    public val rxTime: Instant,
    public val batteryPct: Int? = null,
    public val voltage: Float? = null,
    public val channelUtilizationPct: Float? = null,
    public val airUtilTxPct: Float? = null,
) {
    init {
        require(batteryPct == null || batteryPct in PERCENT) { "Battery out of range" }
    }

    /** `null` also with a 0, which is what a node says when it does not measure it. */
    public val millivolts: Double? get() = voltage?.takeIf { it > 0 }?.let { it * MILLIVOLTS_PER_VOLT }

    private companion object {
        const val MILLIVOLTS_PER_VOLT = 1000.0
    }
}

internal val PERCENT = 0..100
