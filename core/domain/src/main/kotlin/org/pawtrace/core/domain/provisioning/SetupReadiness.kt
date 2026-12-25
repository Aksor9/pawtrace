package org.pawtrace.core.domain.provisioning

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SettingsRepository

/** Whether a collar can be set up now. Everything that it needs comes from the node of the user. */
public sealed interface Readiness {
    public data object NotConnected : Readiness

    /** The gateway would stop listening to the animals that are outside. */
    public data object OutingInProgress : Readiness

    /** The group has no private channel yet. */
    public data object NoGroup : Readiness

    /** The gateway would not hear the collar afterwards. */
    public data class GatewayFirst(
        public val differences: List<NodeChange>,
    ) : Readiness

    public data class Unread(
        public val error: AppError,
    ) : Readiness

    public data class Ready(
        public val gateway: GatewayInfo,
        public val region: String,
        public val group: GroupChannel,
    ) : Readiness
}

/** Looks at what is missing before the user goes for the collar (UJ-02, RF-PRV-05). */
public class SetupReadiness(
    private val gateway: MeshGateway,
    private val setup: NodeSetup,
    private val groups: GroupChannels,
    private val outings: OutingRepository,
    private val settings: SettingsRepository,
) {
    public suspend fun check(): Readiness =
        when {
            outings.active.first() != null -> {
                Readiness.OutingInProgress
            }

            gateway.connectionState.value !is ConnectionState.Ready -> {
                Readiness.NotConnected
            }

            else -> {
                when (val group = groups.read()) {
                    is AppResult.Err -> Readiness.Unread(group.error)
                    is AppResult.Ok -> group.value?.let { compare(it) } ?: Readiness.NoGroup
                }
            }
        }

    private suspend fun compare(group: GroupChannel): Readiness =
        when (val read = setup.read()) {
            is AppResult.Err -> {
                Readiness.Unread(read.error)
            }

            is AppResult.Ok -> {
                val differences = read.value.configuration.differencesWith(group, settings.settings.first())
                val region = read.value.configuration.region
                if (differences.isEmpty() && region != null) {
                    Readiness.Ready(read.value.node, region, group)
                } else {
                    Readiness.GatewayFirst(differences)
                }
            }
        }
}
