package org.pawtrace.app.world

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.hardware.HardwareRegistry
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.provisioning.NodeSetup
import org.pawtrace.core.domain.repository.SecretStore
import javax.inject.Singleton

/** What changes the nodes of the current [World]. As in [WorldModule], nothing that uses it can be a singleton. */
@Module
@InstallIn(SingletonComponent::class)
object WorldSetupModule {
    @Provides
    fun nodeSetup(
        worlds: Worlds,
        hardware: HardwareRegistry,
        protocol: ProtocolProfile,
    ): NodeSetup = NodeSetup(worlds.current.gateway, hardware, protocol)

    /** The key belongs to the phone, and not to what it is connected to. */
    @Provides
    @Singleton
    fun groupChannels(
        secrets: SecretStore,
        masker: SecretMasker,
        protocol: ProtocolProfile,
    ): GroupChannels = GroupChannels(secrets, masker, protocol)
}
