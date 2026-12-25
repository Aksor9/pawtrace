package org.pawtrace.app.world

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.sharing.ChannelLinks
import org.pawtrace.core.domain.sharing.GroupImport
import org.pawtrace.core.domain.sharing.GroupSharing
import org.pawtrace.core.mesh.MeshtasticChannelLinks

/** What the current [World] gives to another phone and takes from it. Nothing that uses it can be a singleton. */
@Module
@InstallIn(SingletonComponent::class)
object WorldSharingModule {
    @Provides
    fun channelLinks(): ChannelLinks = MeshtasticChannelLinks()

    @Provides
    fun groupSharing(
        worlds: Worlds,
        groups: GroupChannels,
        settings: SettingsRepository,
        links: ChannelLinks,
        dispatchers: DispatcherProvider,
    ): GroupSharing =
        with(worlds.current.storage) { GroupSharing(groups, settings, subjects, nodes, links, dispatchers) }

    @Provides
    fun groupImport(
        worlds: Worlds,
        groups: GroupChannels,
        settings: SettingsRepository,
        clock: Clock,
    ): GroupImport = with(worlds.current.storage) { GroupImport(groups, settings, subjects, nodes, clock) }
}
