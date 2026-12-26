package org.pawtrace.app.world

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.launch
import org.pawtrace.app.AppScope
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.common.Logger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.database.PawTraceStorage
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.theme.SubjectPalette
import org.pawtrace.core.domain.diagnostics.CaptureState
import org.pawtrace.core.domain.diagnostics.TrafficCapture
import org.pawtrace.core.domain.ingestion.GroupChannelInUse
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.repository.SecretName
import org.pawtrace.core.domain.repository.SecretStore
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.location.PhoneHeadingSource
import org.pawtrace.core.meshsimulator.Scenario
import org.pawtrace.core.meshsimulator.ScenarioReader
import org.pawtrace.core.meshsimulator.SimulatedLocationSource
import org.pawtrace.core.meshsimulator.SimulatedMeshGateway
import org.pawtrace.core.meshsimulator.collars
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** The demo mode (RF-SIM-03): the animals of a scenario, in a database that only exists in memory. */
class SimulatedWorld
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val settings: SettingsRepository,
        private val clock: Clock,
        private val dispatchers: DispatcherProvider,
        private val logger: Logger,
        @AppScope private val scope: CoroutineScope,
    ) {
        private val scenarios = ScenarioReader()

        /** Starts the scenario from the beginning, and plays it while someone collects. */
        fun play(scenarioId: String): Flow<World> =
            channelFlow {
                // A later version of the app can come without the scenario that the user chose.
                val scenario = find(scenarioId) ?: find(Defaults.DEMO_SCENARIO.default) ?: return@channelFlow
                val storage = PawTraceStorage.openInMemory(context, dispatchers.io)
                try {
                    storage.fill(scenario)
                    val gateway = SimulatedMeshGateway(this, clock, scenarios)
                    val secrets = NodeSecrets(DemoSecrets(), SecretMasker(), DefaultProtocolProfile.value)
                    val channel = GroupChannelInUse(secrets.groups, gateway)
                    // The handshake already brings positions, so it listens before connecting.
                    launch(
                        start = CoroutineStart.UNDISPATCHED,
                    ) { storage.pipeline(channel, settings, logger).run(gateway.events) }
                    launch(
                        start = CoroutineStart.UNDISPATCHED,
                    ) { storage.copyKeeper(clock, logger).run(gateway.events) }
                    val orders = storage.orders(gateway, settings, clock, logger, secrets.pins)
                    launch { orders.run() }
                    val locations = SimulatedLocationSource(scenario, clock)
                    val own = GatewayTarget.Simulated(scenario.id)
                    gateway.connect(own, DefaultProtocolProfile.value).logFailure(logger)
                    val headings = PhoneHeadingSource(context, locations.whereabouts(), clock)
                    val id = "demo/${scenario.id}"
                    val world =
                        World(id, storage, gateway, locations, headings, NoCapture, orders, secrets, isSimulated = true)
                    send(world)
                    // The collar that the user sets up, and then their node again. The world has already gone out, so
                    // the first collar can be there before this looks.
                    world.choice.visit.dropWhile { it == null }.collectLatest { collar ->
                        gateway
                            .connect(collar ?: own, DefaultProtocolProfile.value, isForSetup = collar != null)
                            .logFailure(logger)
                    }
                } finally {
                    closeLater(storage)
                }
            }

        private fun find(scenarioId: String): Scenario? = scenarios.find(scenarioId).logFailure(logger).getOrNull()

        /** One animal for each collar, with the name of its node. */
        private suspend fun PawTraceStorage.fill(scenario: Scenario) {
            val species = initialSpecies(context)
            subjects.addMissingSpecies(species).logFailure(logger)
            scenario.collars.entries.forEachIndexed { index, (num, name) ->
                val color = SubjectPalette[index % SubjectPalette.size]
                val subject =
                    Subject(SubjectId("demo-${num.value}"), name, species.first().id, color, SubjectIcons.INITIAL)
                subjects.save(subject).logFailure(logger)
                nodes.update(Node(num, longName = name)).logFailure(logger)
                // Always, so that the positions that the gateway remembers are theirs too.
                nodes.assign(subject.id, num, Instant.fromEpochMilliseconds(0)).logFailure(logger)
            }
        }

        /** The screens of the demo close after it ends, and until then they read. */
        private fun closeLater(storage: PawTraceStorage) {
            scope.launch {
                delay(CLOSING_TIME)
                storage.close()
            }
        }

        private companion object {
            val CLOSING_TIME = 1.minutes
        }
    }

/** The demo has no radio to listen to. */
internal object NoCapture : TrafficCapture {
    override val state = MutableStateFlow(CaptureState())

    override suspend fun start() = Unit

    override suspend fun stop() = Unit

    override suspend fun read() = ""
}

/** The channel and the PINs of the demo are nobody's secret, and they must not take the place of those of the user. */
private class DemoSecrets : SecretStore {
    private val secrets = ConcurrentHashMap<SecretName, Secret>()

    override suspend fun read(name: SecretName): AppResult<Secret?> = AppResult.Ok(secrets[name])

    override suspend fun write(
        name: SecretName,
        secret: Secret,
    ): AppResult<Unit> {
        secrets[name] = secret
        return AppResult.Ok(Unit)
    }

    override suspend fun delete(name: SecretName): AppResult<Unit> {
        secrets.remove(name)
        return AppResult.Ok(Unit)
    }
}
