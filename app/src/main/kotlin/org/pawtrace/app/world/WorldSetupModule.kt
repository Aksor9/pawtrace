package org.pawtrace.app.world

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.hardware.HardwareRegistry
import org.pawtrace.core.domain.mesh.NodePins
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.provisioning.CollarAccessControl
import org.pawtrace.core.domain.provisioning.CollarSetup
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.provisioning.MeshCheck
import org.pawtrace.core.domain.provisioning.NodeSetup
import org.pawtrace.core.domain.provisioning.SetupReadiness
import org.pawtrace.core.domain.repository.SettingsRepository

/** What changes the nodes of the current [World]. As in [WorldModule], nothing that uses it can be a singleton. */
@Module
@InstallIn(SingletonComponent::class)
object WorldSetupModule {
    @Provides
    fun nodeSetup(
        worlds: Worlds,
        hardware: HardwareRegistry,
        protocol: ProtocolProfile,
    ): NodeSetup = with(worlds.current) { NodeSetup(gateway, hardware, protocol, secrets.pins) }

    @Provides
    fun readiness(
        worlds: Worlds,
        setup: NodeSetup,
        groups: GroupChannels,
        settings: SettingsRepository,
    ): SetupReadiness = with(worlds.current) { SetupReadiness(gateway, setup, groups, storage.outings, settings) }

    @Provides
    fun collarSetup(
        worlds: Worlds,
        setup: NodeSetup,
        settings: SettingsRepository,
        clock: Clock,
        protocol: ProtocolProfile,
    ): CollarSetup =
        with(worlds.current) {
            val check =
                MeshCheck(storage.nodes, storage.positions, storage.commands, orders.scheduler, settings)
            CollarSetup(gateway, choice, setup, check, storage.nodes, storage.collarCopies, settings, clock, protocol)
        }

    @Provides
    fun collarAccess(
        worlds: Worlds,
        protocol: ProtocolProfile,
    ): CollarAccessControl =
        with(worlds.current) {
            CollarAccessControl(storage.nodes, storage.commands, orders.scheduler, gateway, protocol)
        }

    @Provides
    fun groupChannels(worlds: Worlds): GroupChannels = worlds.current.secrets.groups

    @Provides
    fun nodePins(worlds: Worlds): NodePins = worlds.current.secrets.pins
}
