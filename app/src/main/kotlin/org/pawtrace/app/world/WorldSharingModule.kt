package org.pawtrace.app.world

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.backup.AnimalStores
import org.pawtrace.core.domain.backup.BackupStores
import org.pawtrace.core.domain.backup.Backups
import org.pawtrace.core.domain.backup.MapStores
import org.pawtrace.core.domain.export.TrackExport
import org.pawtrace.core.domain.file.TextFiles
import org.pawtrace.core.domain.map.MapKeys
import org.pawtrace.core.domain.map.MapSourceRegistry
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

    @Provides
    fun trackExport(
        worlds: Worlds,
        settings: SettingsRepository,
        files: TextFiles,
        clock: Clock,
        dispatchers: DispatcherProvider,
    ): TrackExport =
        with(worlds.current.storage) {
            TrackExport(subjects, outings, positions, settings, files, clock, dispatchers)
        }

    /** The screens do not offer them in the demo, whose animals are not of the user. */
    @Provides
    fun backups(
        stores: BackupStores,
        files: TextFiles,
        clock: Clock,
        dispatchers: DispatcherProvider,
    ): Backups = Backups(stores, files, clock, dispatchers)

    @Provides
    fun backupStores(
        worlds: Worlds,
        settings: SettingsRepository,
        maps: MapStores,
    ): BackupStores =
        with(worlds.current.storage) {
            val secrets = worlds.current.secrets
            val animals = AnimalStores(subjects, nodes, collarCopies, history, secrets.pins)
            BackupStores(animals, gateways, alerts, places, maps, secrets.groups, settings)
        }

    @Provides
    fun mapStores(
        sources: MapSourceRegistry,
        keys: MapKeys,
    ): MapStores = MapStores(sources, keys)
}
