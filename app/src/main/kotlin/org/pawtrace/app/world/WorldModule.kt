package org.pawtrace.app.world

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.domain.device.HeadingSource
import org.pawtrace.core.domain.diagnostics.TrafficCapture
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.tracking.ConnectionChoice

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
    fun subjects(worlds: Worlds): SubjectRepository = worlds.current.storage.subjects

    @Provides
    fun nodes(worlds: Worlds): NodeRepository = worlds.current.storage.nodes

    @Provides
    fun gateways(worlds: Worlds): GatewayRepository = worlds.current.storage.gateways

    @Provides
    fun choice(worlds: Worlds): ConnectionChoice = worlds.current.choice

    @Provides
    fun headings(worlds: Worlds): HeadingSource = worlds.current.headings

    @Provides
    fun capture(worlds: Worlds): TrafficCapture = worlds.current.capture

    @Provides
    fun alerts(worlds: Worlds): AlertRepository = worlds.current.storage.alerts

    @Provides
    fun outings(worlds: Worlds): OutingRepository = worlds.current.storage.outings

    @Provides
    fun positions(worlds: Worlds): PositionRepository = worlds.current.storage.positions

    @Provides
    fun places(worlds: Worlds): PlaceRepository = worlds.current.storage.places
}
