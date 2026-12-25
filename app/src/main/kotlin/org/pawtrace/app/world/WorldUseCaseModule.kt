package org.pawtrace.app.world

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.activity.LiveActivity
import org.pawtrace.core.domain.device.BatterySaver
import org.pawtrace.core.domain.device.Notifier
import org.pawtrace.core.domain.file.TextFiles
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.map.Terrain
import org.pawtrace.core.domain.nodes.NodeDirectory
import org.pawtrace.core.domain.outing.OutingChecks
import org.pawtrace.core.domain.outing.OutingJournal
import org.pawtrace.core.domain.outing.OutingKeeper
import org.pawtrace.core.domain.place.PlaceKeeper
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.subject.SubjectEditor
import org.pawtrace.core.domain.tracking.GatewayMonitor
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import org.pawtrace.core.domain.tracking.UserLocator

/** What the screens do with the ports of the current [World]. As in [WorldModule], nothing can be a singleton. */
@Module
@InstallIn(SingletonComponent::class)
object WorldUseCaseModule {
    @Provides
    fun subjectEditor(
        worlds: Worlds,
        clock: Clock,
    ): SubjectEditor = with(worlds.current.storage) { SubjectEditor(subjects, photos, nodes, clock) }

    @Provides
    fun nodeDirectory(worlds: Worlds): NodeDirectory =
        with(worlds.current) { NodeDirectory(storage.nodes, storage.subjects, storage.positions, gateway) }

    @Provides
    fun gatewayMonitor(
        worlds: Worlds,
        settings: SettingsRepository,
    ): GatewayMonitor = with(worlds.current) { GatewayMonitor(gateway, storage.telemetry, settings) }

    @Provides
    fun userLocator(
        worlds: Worlds,
        saver: BatterySaver,
        settings: SettingsRepository,
        clock: Clock,
    ): UserLocator = with(worlds.current) { UserLocator(locations, gateway, storage.positions, saver, settings, clock) }

    @Provides
    fun statusMonitor(
        worlds: Worlds,
        settings: SettingsRepository,
        clock: Clock,
    ): SubjectStatusMonitor = worlds.current.storage.statusMonitor(settings, clock)

    @Provides
    fun outingKeeper(
        worlds: Worlds,
        settings: SettingsRepository,
        clock: Clock,
    ): OutingKeeper = OutingKeeper(worlds.current.storage.outings, settings, clock)

    @Provides
    fun outingChecks(
        monitor: SubjectStatusMonitor,
        gateway: GatewayMonitor,
        regions: MapRegionStore,
        locator: UserLocator,
        notifier: Notifier,
        settings: SettingsRepository,
    ): OutingChecks = OutingChecks(monitor, gateway, regions, locator, notifier, settings)

    @Provides
    fun liveActivity(
        worlds: Worlds,
        terrain: Terrain,
        settings: SettingsRepository,
        clock: Clock,
    ): LiveActivity =
        with(
            worlds.current.storage,
        ) { LiveActivity(outings, positions, userTracks, subjects, terrain, settings, clock) }

    @Provides
    fun outingJournal(
        worlds: Worlds,
        live: LiveActivity,
        clock: Clock,
    ): OutingJournal =
        with(worlds.current.storage) { OutingJournal(outings, subjects, activities, live, alerts, clock) }

    @Provides
    fun placeKeeper(
        worlds: Worlds,
        files: TextFiles,
    ): PlaceKeeper = with(worlds.current.storage) { PlaceKeeper(places, alerts, files) }

    @Provides
    fun tracks(
        worlds: Worlds,
        settings: SettingsRepository,
        clock: Clock,
    ): SubjectTracks = with(worlds.current.storage) { SubjectTracks(subjects, positions, settings, clock) }
}
