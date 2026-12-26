package org.pawtrace.core.domain.provisioning

import org.pawtrace.core.domain.hardware.HardwareCapabilities
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults

/** The connected node as it is now. */
public data class NodeSnapshot(
    public val node: GatewayInfo,
    public val configuration: NodeConfiguration,
    public val capabilities: HardwareCapabilities,
    /** The PIN that it will have if anyone can connect to it now (RF-PRV-08). */
    public val ownPin: NodePin,
)

/** Something of a template that a model can not do, so it is not written (RF-PRV-07). */
public enum class TemplateLimit {
    NO_BUZZER,

    /** The app does not know the model, so it does not promise that it rings. */
    UNKNOWN_BUZZER,

    /** Some of what the template asks in the positions. */
    POSITION_FLAGS,

    /** Too many nodes can already give it orders, and nobody knows which one is not needed any more. */
    ADMINISTRATORS,

    /** Those of its copy and the node of the user are too many, so only the last one is written. */
    OLD_ADMINISTRATORS,
}

/** What the app would do to a node. */
public data class SetupPlan(
    /**
     * Everything that is written, also what the node already has. A new role changes other things by itself,
     * and after a write that failed half-way nobody knows what the node kept.
     */
    public val values: NodeConfiguration,
    /** What will be different, for the user to accept it. */
    public val changes: List<NodeChange>,
    public val limits: Set<TemplateLimit> = emptySet(),
) {
    /** The user can edit a template until it writes nothing. */
    public val isEmpty: Boolean get() = values == NodeConfiguration()

    public companion object {
        /**
         * @param group `null` leaves the radio and the channels of the node as they are.
         * @param own what is only for this node, and not for all those with its [template].
         */
        public fun of(
            template: NodeTemplate,
            settings: AppSettings,
            snapshot: NodeSnapshot,
            group: GroupChannel?,
            own: NodeConfiguration = NodeConfiguration(),
        ): SetupPlan {
            val network = group?.let(settings::networkOf) ?: NodeConfiguration()
            val lock = NodeConfiguration(bluetooth = snapshot.configuration.bluetooth?.securedWith(snapshot.ownPin))
            val wanted =
                template
                    .valuesIn(settings)
                    .updatedWith(lock)
                    .updatedWith(network)
                    .updatedWith(own)
            val values = wanted.adaptedTo(snapshot.capabilities)
            return SetupPlan(
                values,
                changes = snapshot.configuration.changesTo(values),
                limits =
                    setOfNotNull(
                        when {
                            values.externalNotificationBell == wanted.externalNotificationBell -> null
                            snapshot.capabilities.isKnown -> TemplateLimit.NO_BUZZER
                            else -> TemplateLimit.UNKNOWN_BUZZER
                        },
                        TemplateLimit.POSITION_FLAGS.takeIf { values.positionFlags != wanted.positionFlags },
                    ),
            )
        }
    }
}

private fun NodeConfiguration.adaptedTo(model: HardwareCapabilities): NodeConfiguration =
    copy(
        externalNotificationBell = externalNotificationBell.takeIf { it == false || model.hasBuzzer },
        // An unknown model gets all of them: it leaves out those that it does not have.
        positionFlags = if (model.isKnown) positionFlags?.intersect(model.positionFlags) else positionFlags,
    )
