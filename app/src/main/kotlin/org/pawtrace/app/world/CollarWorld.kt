package org.pawtrace.app.world

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import org.pawtrace.app.AppScope
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.common.Logger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.domain.diagnostics.EventWatch
import org.pawtrace.core.domain.diagnostics.PacketRecorder
import org.pawtrace.core.domain.ingestion.GroupChannelInUse
import org.pawtrace.core.domain.nodes.UnassignedNodeRetention
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.repository.SecretStore
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.location.PhoneHeadingSource
import org.pawtrace.core.location.PhoneLocationSource
import org.pawtrace.core.mesh.MeshtasticGateway
import javax.inject.Inject
import javax.inject.Singleton

/** The private channel of the nodes of the user, with its key encrypted in the phone. */
@Singleton
class PhoneGroups
    @Inject
    constructor(
        secrets: SecretStore,
        masker: SecretMasker,
        protocol: ProtocolProfile,
    ) {
        val channels = GroupChannels(secrets, masker, protocol)
    }

/** The animals of the user. It lasts as long as the process, because it keeps the connection. */
@Singleton
class CollarWorld
    @Inject
    constructor(
        @ApplicationContext context: Context,
        dispatchers: DispatcherProvider,
        clock: Clock,
        settings: SettingsRepository,
        logger: Logger,
        storage: PawTraceStorage,
        groups: PhoneGroups,
        @AppScope scope: CoroutineScope,
    ) {
        private val phone = PhoneLocationSource(context)
        private val gateway = MeshtasticGateway(context, scope, settings, clock, logger, dispatchers.io)

        val world =
            World(
                id = "collars",
                storage = storage,
                gateway = gateway,
                locations = phone,
                headings = PhoneHeadingSource(context, phone::lastKnown, clock),
                capture = gateway.capture,
                orders = storage.orders(gateway, settings, clock, logger),
                groups = groups.channels,
                isSimulated = false,
            )

        init {
            scope.launch { storage.subjects.addMissingSpecies(initialSpecies(context)).logFailure(logger) }
            // A demo does not need it: its nodes are nobody's, and it does not last.
            scope.launch { UnassignedNodeRetention(storage.nodes, storage.gateways, settings, clock).run() }
            // The handshake already brings positions, so it listens before anyone can connect.
            val channel = GroupChannelInUse(world.groups, gateway)
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                storage.pipeline(channel, settings, logger).run(gateway.events)
            }
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                PacketRecorder(storage.packets, settings, logger).run(gateway.packets)
            }
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                EventWatch(gateway, storage.outings, logger).run()
            }
            scope.launch { world.orders.run() }
        }
    }
