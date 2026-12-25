package org.pawtrace.core.domain.provisioning

import org.pawtrace.core.domain.hardware.HardwareCapabilities
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.settings.AppSettings

/** The connected node as it is now. */
public data class NodeSnapshot(
    public val node: GatewayInfo,
    public val configuration: NodeConfiguration,
    public val capabilities: HardwareCapabilities,
)

/** Something of a template that a model can not do, so it is not written (RF-PRV-07). */
public enum class TemplateLimit {
    NO_BUZZER,

    /** The app does not know the model, so it does not promise that it rings. */
    UNKNOWN_BUZZER,

    /** Some of what the template asks in the positions. */
    POSITION_FLAGS,
}

/** What a template would do to a node. */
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
        public fun of(
            template: NodeTemplate,
            settings: AppSettings,
            snapshot: NodeSnapshot,
        ): SetupPlan {
            val wanted = template.valuesIn(settings)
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
