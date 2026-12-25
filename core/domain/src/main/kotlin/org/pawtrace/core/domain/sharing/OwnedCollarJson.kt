package org.pawtrace.core.domain.sharing

import kotlinx.serialization.Serializable
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.nodes.OwnedCollar
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import kotlin.time.Instant

/** Whose a collar is, in the documents of a group (ADR-014) and of a backup (ADR-015). */
@Serializable
internal class OwnedCollarJson(
    /** As `!a1b2c3d4`. */
    val node: String,
    val owner: OwnerJson,
    val positionSec: Int,
    val gpsSec: Int,
    val setUpAt: String,
) {
    fun toModel(): OwnedCollar =
        OwnedCollar(nodeOf(node), owner.toModel(), TrackerIntervals(positionSec, gpsSec), Instant.parse(setUpAt))

    companion object {
        fun of(collar: OwnedCollar) =
            with(collar) {
                OwnedCollarJson(
                    node.userId,
                    OwnerJson.of(owner),
                    intervals.positionSec,
                    intervals.gpsSec,
                    setUpAt.toString(),
                )
            }
    }
}

/** The gateway of whoever set up a collar. */
@Serializable
internal class OwnerJson(
    val node: String,
    val name: String,
    val shortName: String,
    /** Its public key, in Base64. */
    val nodeKey: String,
) {
    fun toModel() = NodeContact(nodeOf(node), NodeName(name, shortName), PublicKey(nodeKey))

    companion object {
        fun of(owner: NodeContact) = with(owner) { OwnerJson(node.userId, name.long, name.short, publicKey.base64) }
    }
}

internal fun nodeOf(text: String): NodeNum = requireNotNull(NodeNum.ofUserId(text)) { "Wrong node" }
