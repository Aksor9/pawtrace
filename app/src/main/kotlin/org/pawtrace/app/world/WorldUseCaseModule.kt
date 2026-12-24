package org.pawtrace.app.world

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.device.BatterySaver
import org.pawtrace.core.domain.nodes.NodeDirectory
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
    ): SubjectStatusMonitor =
        with(worlds.current.storage) { SubjectStatusMonitor(subjects, nodes, positions, alerts, settings, clock) }

    @Provides
    fun tracks(
        worlds: Worlds,
        settings: SettingsRepository,
        clock: Clock,
    ): SubjectTracks = with(worlds.current.storage) { SubjectTracks(subjects, positions, settings, clock) }
}
