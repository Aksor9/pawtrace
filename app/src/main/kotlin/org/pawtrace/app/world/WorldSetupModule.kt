package org.pawtrace.app.world

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.domain.hardware.HardwareRegistry
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.provisioning.NodeSetup

/** What changes the nodes of the current [World]. As in [WorldModule], nothing can be a singleton. */
@Module
@InstallIn(SingletonComponent::class)
object WorldSetupModule {
    @Provides
    fun nodeSetup(
        worlds: Worlds,
        hardware: HardwareRegistry,
        protocol: ProtocolProfile,
    ): NodeSetup = NodeSetup(worlds.current.gateway, hardware, protocol)
}
