package org.pawtrace.feature.provisioning.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.configurable
import org.pawtrace.core.domain.nodes.KnownNode
import org.pawtrace.core.domain.nodes.NodeDirectory
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.provisioning.NodeSetup
import org.pawtrace.core.domain.provisioning.NodeSnapshot
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.provisioning.SetupPlan
import org.pawtrace.core.domain.provisioning.SetupStep
import org.pawtrace.core.domain.provisioning.differencesWith
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.model.NodeNum
import javax.inject.Inject

/** Applies a template to the node that is connected to the phone (RF-PRV-02). */
@HiltViewModel
class NodeSetupViewModel
    @Inject
    constructor(
        mesh: MeshGateway,
        directory: NodeDirectory,
        settings: SettingsRepository,
        channels: GroupChannels,
        private val setup: NodeSetup,
        private val profile: ProtocolProfile,
    ) : ViewModel() {
        private val work = MutableStateFlow(Work())

        /** One thing at a time with the node. */
        private var job: Job? = null

        val state: StateFlow<NodeSetupUiState> =
            combine(work, directory.nodes, settings.settings, channels.channel, ::stateOf)
                .stateIn(viewModelScope, SharingStarted.Eagerly, NodeSetupUiState.Loading)

        init {
            viewModelScope.launch {
                mesh.connectionState
                    .map { it.own?.nodeNum }
                    .distinctUntilChanged()
                    .collect(::follow)
            }
        }

        fun onEvent(event: NodeSetupUiEvent) {
            when (event) {
                is NodeSetupUiEvent.ReadAgainClicked -> {
                    read()
                }

                is NodeSetupUiEvent.TemplateChosen -> {
                    work.update { if (it.isBusy) it else it.copy(chosen = event.template, step = null) }
                }

                is NodeSetupUiEvent.RegionChosen -> {
                    work.update { if (it.isBusy) it else it.copy(region = event.region, step = null) }
                }

                is NodeSetupUiEvent.WriteClicked -> {
                    (state.value as? NodeSetupUiState.Content)?.let { write(it.plan.values) }
                }

                is NodeSetupUiEvent.CheckClicked -> {
                    start { onStep(setup.check()) }
                }
            }
        }

        /** While a node restarts after a write, it is normal that it goes away and comes back. */
        private fun follow(node: NodeNum?) {
            val now = work.value
            val own = now.snapshot?.node?.nodeNum
            val isExpected = if (now.isBusy) node == null || node == own else now.step != null && node == own
            if (isExpected) return
            job?.cancel()
            job = null
            work.update { Work(chosen = it.chosen, isConnected = node != null) }
            if (node != null) read()
        }

        private fun read() =
            start {
                work.update { it.copy(failure = null) }
                when (val result = setup.read()) {
                    is AppResult.Ok -> work.update { it.copy(snapshot = result.value) }
                    is AppResult.Err -> work.update { it.copy(failure = result.error) }
                }
            }

        private fun write(values: NodeConfiguration) {
            if (values == NodeConfiguration()) return
            start {
                work.update { it.copy(written = values) }
                setup.write(values).collect(::onStep)
            }
        }

        private fun onStep(step: SetupStep) {
            work.update {
                it.copy(step = step, snapshot = (step as? SetupStep.Checked)?.snapshot ?: it.snapshot)
            }
        }

        private fun start(action: suspend () -> Unit) {
            if (job?.isActive == true) return
            job = viewModelScope.launch { action() }
        }

        private fun stateOf(
            work: Work,
            nodes: List<KnownNode>,
            settings: AppSettings,
            group: AppResult<GroupChannel?>,
        ): NodeSetupUiState {
            val snapshot = work.snapshot
            return when {
                // Without knowing the channel, the node could end in another one.
                group is AppResult.Err -> {
                    NodeSetupUiState.Unread(group.error)
                }

                work.isConnected == false -> {
                    NodeSetupUiState.NotConnected
                }

                snapshot != null -> {
                    contentOf(
                        work,
                        snapshot,
                        nodes,
                        settings,
                        (group as? AppResult.Ok)?.value,
                    )
                }

                work.failure != null -> {
                    NodeSetupUiState.Unread(work.failure)
                }

                else -> {
                    NodeSetupUiState.Loading
                }
            }
        }

        private fun contentOf(
            work: Work,
            snapshot: NodeSnapshot,
            nodes: List<KnownNode>,
            settings: AppSettings,
            group: GroupChannel?,
        ): NodeSetupUiState.Content {
            val known = nodes.find { it.node.num == snapshot.node.nodeNum }
            // Nobody wants to turn their own node into a collar by mistake.
            val template = work.chosen ?: if (known?.wearer != null) NodeTemplate.TRACKER else NodeTemplate.GATEWAY
            val plan = SetupPlan.of(template, settings, snapshot, group, NodeConfiguration(region = work.region))
            return NodeSetupUiState.Content(
                name = known?.node?.longName,
                model = snapshot.capabilities.productName ?: snapshot.node.hwModel,
                template = template,
                plan = plan,
                hasGroup = group != null,
                region = RegionChoice(profile.regions, work.region).takeIf { snapshot.configuration.region == null },
                leavesCollarsBehind =
                    known?.wearer == null &&
                        nodes.any { it.wearer != null } &&
                        group != null &&
                        snapshot.configuration.differencesWith(group, settings).isNotEmpty(),
                isChannelPublic = MAIN_CHANNEL in snapshot.node.publicChannels,
                // The user can edit the template after a write, and then what happened says nothing of this one.
                progress = if (plan.values == work.written) work.step.toProgress() else SetupProgress.None,
            )
        }

        private data class Work(
            /** `null` until the app knows it. */
            val isConnected: Boolean? = null,
            val snapshot: NodeSnapshot? = null,
            val failure: AppError? = null,
            /** `null` until the user chooses. */
            val chosen: NodeTemplate? = null,
            /** What the user chose for a node that had none. */
            val region: String? = null,
            val written: NodeConfiguration? = null,
            val step: SetupStep? = null,
        ) {
            val isBusy: Boolean get() = step is SetupStep.Writing || step is SetupStep.Restarting
        }

        private companion object {
            const val MAIN_CHANNEL = 0
        }
    }

/** Another screen looks after the collars that are being set up. */
private val ConnectionState.own: GatewayInfo? get() = configurable.takeUnless { this is ConnectionState.SettingUp }

private fun SetupStep?.toProgress(): SetupProgress =
    when (this) {
        null -> SetupProgress.None
        is SetupStep.Writing -> SetupProgress.Writing
        is SetupStep.Restarting -> SetupProgress.Restarting
        is SetupStep.Checked -> SetupProgress.Done
        is SetupStep.NotWritten -> SetupProgress.Failed(error)
        is SetupStep.Unchecked -> SetupProgress.Unchecked(error)
    }
