package org.pawtrace.app.world

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.device.BatterySaver
import org.pawtrace.core.domain.device.HeadingSource
import org.pawtrace.core.domain.diagnostics.TrafficCapture
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.tracking.ConnectionChoice
import org.pawtrace.core.domain.tracking.GatewayMonitor
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import org.pawtrace.core.domain.tracking.UserLocator

/**
 * Gives each new screen the ports of the current [World]. Nothing here can be a singleton: it would stay
 * in the world where it was born.
 */
@Module
@InstallIn(SingletonComponent::class)
object WorldModule {
    @Provides
    fun gateway(worlds: Worlds): MeshGateway = worlds.current.gateway

    @Provides
    fun gateways(worlds: Worlds): GatewayRepository = worlds.current.storage.gateways

    @Provides
    fun choice(worlds: Worlds): ConnectionChoice = worlds.current.choice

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
    fun headings(worlds: Worlds): HeadingSource = worlds.current.headings

    @Provides
    fun capture(worlds: Worlds): TrafficCapture = worlds.current.capture

    @Provides
    fun outings(worlds: Worlds): OutingRepository = worlds.current.storage.outings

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
