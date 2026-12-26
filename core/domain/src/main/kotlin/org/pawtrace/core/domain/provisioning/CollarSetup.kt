package org.pawtrace.core.domain.provisioning

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.GatewayProblem
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.nodes.OwnedCollar
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.CollarCopyRepository
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.ConnectionChoice
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** How the setup of a collar goes on, once the user has accepted its changes. */
public sealed interface CollarStep {
    public data object Writing : CollarStep

    /** The app is still connected to the collar, to try again. */
    public data class NotWritten(
        public val error: AppError,
    ) : CollarStep

    public data object Restarting : CollarStep

    /** The app goes back to the gateway. */
    public data class Returning(
        /** What the collar should have and does not. */
        public val missing: List<NodeChange> = emptyList(),
    ) : CollarStep

    /** The last one is over. */
    public data class Checking(
        public val check: CollarCheck,
    ) : CollarStep
}

/**
 * Goes from the gateway to a new collar, sets it up, comes back and looks for it in the mesh (UJ-02). Whoever
 * uses it has to [leave] at the end, or the app stays with the collar.
 */
public class CollarSetup(
    private val gateway: MeshGateway,
    private val choice: ConnectionChoice,
    private val setup: NodeSetup,
    private val check: MeshCheck,
    private val nodes: NodeRepository,
    private val copies: CollarCopyRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val profile: ProtocolProfile,
) {
    /**
     * Connects to the collar instead of to the gateway, and reads how it is. It waits as long as it takes,
     * because the user can still be on the way. If it fails, the app goes back to the gateway.
     */
    public suspend fun visit(collar: GatewayTarget): AppResult<NodeSnapshot> {
        choice.visit(collar)
        val state = gateway.connectionState.first { it is ConnectionState.SettingUp || it is ConnectionState.Failed }
        val failure =
            when (state) {
                is ConnectionState.Failed -> state.cause.error
                is ConnectionState.SettingUp -> state.problems.find { it == GatewayProblem.FIRMWARE_TOO_OLD }?.error
                else -> null
            }
        val result = if (failure == null) setup.read() else AppResult.Err(failure)
        if (result is AppResult.Err) leave()
        return result
    }

    /** Back to the gateway. */
    public fun leave(): Unit = choice.endVisit()

    /** `null` if it does not fit in a node. */
    public fun nameOf(text: String): NodeName? {
        val name = text.trim()
        val fits = name.isNotEmpty() && name.encodeToByteArray().size <= profile.nodeNameMaxBytes
        return if (fits) NodeName(name, name.startWithin(profile.nodeShortNameMaxBytes)) else null
    }

    /**
     * How the [collar] was, and then, if it is new, how the others are. A reset can give another number to a node,
     * and a new collar can take the place of one that broke.
     */
    public suspend fun copiesFor(collar: NodeSnapshot): List<CollarCopy> {
        val (own, others) = copies.copies.first().partition { it.node == collar.node.nodeNum }
        return if (collar.isNew) (own + others).distinctBy { it.name } else own
    }

    /**
     * What the app would write in the [collar].
     *
     * @param home the gateway and its network, which are those of the collar from now on.
     * @param name `null` leaves the one that it has.
     * @param copy leaves the collar as this says, instead of as the template of the [settings].
     */
    public fun plan(
        collar: NodeSnapshot,
        home: Readiness.Ready,
        name: NodeName?,
        settings: AppSettings,
        copy: CollarCopy? = null,
    ): SetupPlan {
        val needed =
            collar.configuration.administrators.orEmpty() + listOfNotNull(home.gateway.contact?.publicKey)
        val wanted = needed + copy?.configuration?.administrators.orEmpty()
        val (administrators, limit) =
            when {
                wanted.size <= profile.maxAdminKeys -> wanted to null
                needed.size <= profile.maxAdminKeys -> needed to TemplateLimit.OLD_ADMINISTRATORS
                else -> null to TemplateLimit.ADMINISTRATORS
            }
        val own =
            (copy?.configuration ?: NodeConfiguration())
                .copy(administrators = null)
                .updatedWith(NodeConfiguration(home.region, name = name, administrators = administrators))
        val plan = SetupPlan.of(NodeTemplate.TRACKER, settings, collar, home.group, own)
        return plan.copy(limits = plan.limits + setOfNotNull(limit))
    }

    /**
     * Writes the [values] in the [collar] that the app is visiting, and everything that comes after.
     *
     * @param copy where the values come from. If its Bluetooth was off, it goes off again.
     */
    public fun write(
        collar: NodeSnapshot,
        values: NodeConfiguration,
        home: GatewayInfo,
        copy: CollarCopy? = null,
    ): Flow<CollarStep> =
        flow {
            val patience = settings.settings.first()[Defaults.PRV_CHECK_TIMEOUT_SEC].seconds
            setup.write(values, patience).collect { step ->
                when (step) {
                    is SetupStep.Writing -> {
                        emit(CollarStep.Writing)
                    }

                    is SetupStep.NotWritten -> {
                        emit(CollarStep.NotWritten(step.error))
                    }

                    is SetupStep.Restarting -> {
                        emit(CollarStep.Restarting)
                    }

                    is SetupStep.Checked -> {
                        goBack(step.snapshot, home, copy, step.snapshot.configuration.changesTo(values))
                    }

                    // It can still appear in the mesh, and it has probably done as it was told.
                    is SetupStep.Unchecked -> {
                        goBack(collar.after(values), home, copy)
                    }
                }
            }
        }

    /** Looks for it again, after the user has done something. */
    public fun lookFor(
        collar: NodeNum,
        copy: CollarCopy? = null,
        since: Instant = clock.now(),
    ): Flow<CollarStep.Checking> =
        check.run(collar, since, leavesBluetooth = copy?.isBluetoothOn == false).map(CollarStep::Checking)

    /** It introduces each one to the other. If it could not, they do it by themselves in ten minutes (SDD §9.8). */
    private suspend fun FlowCollector<CollarStep>.goBack(
        collar: NodeSnapshot,
        home: GatewayInfo,
        copy: CollarCopy?,
        missing: List<NodeChange> = emptyList(),
    ) {
        home.contact?.let { gateway.introduce(it) }
        val since = clock.now()
        leave()
        emit(CollarStep.Returning(missing))
        gateway.connectionState.first { it is ConnectionState.Ready && it.gateway.nodeNum == home.nodeNum }
        collar.node.contact?.let { gateway.introduce(it) }
        remember(collar, home.contact)
        emitAll(lookFor(collar.node.nodeNum, copy, since))
    }

    /** The user had it in the hand, so a new key is not a stranger (SDD §15.2). */
    private suspend fun remember(
        collar: NodeSnapshot,
        owner: NodeContact?,
    ) {
        val node = collar.node
        val name = node.contact?.name
        nodes.update(
            Node(
                node.nodeNum,
                longName = name?.long,
                shortName = name?.short,
                hwModel = node.hwModel,
                publicKey = node.contact?.publicKey,
                firmware = node.firmware,
            ),
        )
        nodes.trustNewKey(node.nodeNum, clock.now())
        collar.configuration.bluetooth?.let { nodes.saveBluetooth(node.nodeNum, it.state) }
        copies.save(CollarCopy.of(node.nodeNum, collar.configuration, clock.now()))
        val intervals = collar.configuration.intervals
        if (owner != null && intervals != null) {
            nodes.saveCollar(OwnedCollar(node.nodeNum, owner, intervals, clock.now()))
        }
    }
}

private fun NodeSnapshot.after(changes: NodeConfiguration) = copy(configuration = configuration.updatedWith(changes))

/** Without cutting a character. */
private fun String.startWithin(bytes: Int): String {
    var end = 0
    while (end < length) {
        val next = offsetByCodePoints(end, 1)
        if (substring(0, next).encodeToByteArray().size > bytes) break
        end = next
    }
    return substring(0, end)
}
