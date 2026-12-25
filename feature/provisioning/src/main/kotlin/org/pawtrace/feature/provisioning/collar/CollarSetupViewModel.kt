package org.pawtrace.feature.provisioning.collar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NodeFinder
import org.pawtrace.core.domain.mesh.NodeSearch
import org.pawtrace.core.domain.nodes.KnownNode
import org.pawtrace.core.domain.nodes.NodeDirectory
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.provisioning.CollarCheck
import org.pawtrace.core.domain.provisioning.CollarCopy
import org.pawtrace.core.domain.provisioning.CollarSetup
import org.pawtrace.core.domain.provisioning.CollarStep
import org.pawtrace.core.domain.provisioning.NodeChange
import org.pawtrace.core.domain.provisioning.NodeSnapshot
import org.pawtrace.core.domain.provisioning.Readiness
import org.pawtrace.core.domain.provisioning.SetupPlan
import org.pawtrace.core.domain.provisioning.SetupReadiness
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Subject
import javax.inject.Inject

/** Takes the user from a new collar to one that works (UJ-02). */
@HiltViewModel
class CollarSetupViewModel
    @Inject
    constructor(
        mesh: MeshGateway,
        profile: ProtocolProfile,
        directory: NodeDirectory,
        subjects: SubjectRepository,
        private val readiness: SetupReadiness,
        private val collars: CollarSetup,
        private val settings: SettingsRepository,
    ) : ViewModel() {
        private val finder = NodeFinder(viewModelScope, mesh, profile)
        private val stage = MutableStateFlow<Stage>(Stage.Preparing)

        /** One collar at a time. */
        private var job: Job? = null

        val state: StateFlow<CollarSetupUiState> =
            combine(
                stage,
                finder.search,
                mesh.connectionState,
                directory.nodes,
                subjects.subjects,
                ::stateOf,
            ).stateIn(viewModelScope, SharingStarted.Eagerly, CollarSetupUiState.Loading)

        fun onEvent(event: CollarSetupUiEvent) {
            when (event) {
                is CollarSetupUiEvent.Shown -> {
                    if (stage.value is Stage.Preparing || stage.value is Stage.Blocked) prepare()
                }

                is CollarSetupUiEvent.SearchClicked -> {
                    finder.start()
                }

                is CollarSetupUiEvent.StopSearchClicked -> {
                    finder.stop()
                }

                is CollarSetupUiEvent.NodeChosen -> {
                    (stage.value as? Stage.Searching)?.let { visit(event.node.target, event.name, it.home) }
                }

                is CollarSetupUiEvent.CancelClicked -> {
                    cancel()
                }

                is CollarSetupUiEvent.NameChanged -> {
                    edit { it.copy(name = event.name) }
                }

                is CollarSetupUiEvent.CopyChosen -> {
                    edit { it.with(event.copy) }
                }

                is CollarSetupUiEvent.WriteClicked -> {
                    (stage.value as? Stage.Reviewing)?.let(::write)
                }

                is CollarSetupUiEvent.LookAgainClicked -> {
                    (stage.value as? Stage.Checking)?.let(::lookAgain)
                }

                is CollarSetupUiEvent.AnotherClicked -> {
                    prepare()
                }
            }
        }

        /** The user can leave at any moment, and their node is what matters in the mountain. */
        override fun onCleared() {
            collars.leave()
        }

        private fun prepare() =
            start {
                stage.value = Stage.Preparing
                val home = readiness.check()
                stage.value = if (home is Readiness.Ready) Stage.Searching(home) else Stage.Blocked(home)
            }

        private fun visit(
            collar: GatewayTarget,
            name: String,
            home: Readiness.Ready,
        ) {
            finder.stop()
            start {
                stage.value = Stage.Visiting(home, name)
                stage.value =
                    when (val read = collars.visit(collar)) {
                        is AppResult.Err -> {
                            Stage.Searching(home, read.error)
                        }

                        is AppResult.Ok -> {
                            val copies = collars.copiesFor(read.value)
                            val review = Stage.Reviewing(home, read.value, settings.settings.first(), copies, name)
                            // A new collar is usually a new one, but this one has lost what it had.
                            review.with(copies.firstOrNull { it.isLostIn(read.value) })
                        }
                    }
            }
        }

        private fun cancel() {
            val home = stage.value.home ?: return
            job?.cancel()
            collars.leave()
            stage.value = Stage.Searching(home)
        }

        private fun edit(change: (Stage.Reviewing) -> Stage.Reviewing) {
            (stage.value as? Stage.Reviewing)?.let { stage.value = change(it) }
        }

        private fun write(review: Stage.Reviewing) {
            val name = collars.nameOf(review.name) ?: return
            val plan = review.plan
            var missing = emptyList<NodeChange>()
            start {
                collars.write(review.collar, plan.values, review.home.gateway, review.copy).collect { step ->
                    stage.value =
                        when (step) {
                            is CollarStep.Writing -> {
                                Stage.Working(WorkStep.WRITING)
                            }

                            is CollarStep.NotWritten -> {
                                review.copy(error = step.error)
                            }

                            is CollarStep.Restarting -> {
                                Stage.Working(WorkStep.RESTARTING)
                            }

                            is CollarStep.Returning -> {
                                missing = step.missing
                                Stage.Working(WorkStep.RETURNING)
                            }

                            is CollarStep.Checking -> {
                                Stage.Checking(review.collar.node.nodeNum, name.long, step.check, missing, review.copy)
                            }
                        }
                }
            }
        }

        private fun lookAgain(last: Stage.Checking) =
            start { collars.lookFor(last.collar, last.copy).collect { stage.value = last.copy(check = it.check) } }

        private fun start(action: suspend () -> Unit) {
            job?.cancel()
            job = viewModelScope.launch { action() }
        }

        private val Stage.Reviewing.plan: SetupPlan
            get() = collars.plan(collar, home, collars.nameOf(name), settings, copy)

        private fun stateOf(
            stage: Stage,
            search: NodeSearch,
            connection: ConnectionState,
            nodes: List<KnownNode>,
            animals: List<Subject>,
        ): CollarSetupUiState =
            when (stage) {
                is Stage.Preparing -> {
                    CollarSetupUiState.Loading
                }

                is Stage.Blocked -> {
                    CollarSetupUiState.Blocked(stage.reason)
                }

                is Stage.Searching -> {
                    CollarSetupUiState.Search(search, stage.failure)
                }

                is Stage.Visiting -> {
                    CollarSetupUiState.Connecting(stage.name, connection)
                }

                is Stage.Reviewing -> {
                    CollarSetupUiState.Review(
                        stage.name,
                        isNameValid = collars.nameOf(stage.name) != null,
                        model = stage.collar.capabilities.productName ?: stage.collar.node.hwModel,
                        plan = stage.plan,
                        copies = stage.copies,
                        copy = stage.copy,
                        isLost = stage.copies.any { it.isLostIn(stage.collar) },
                        error = stage.error,
                    )
                }

                is Stage.Working -> {
                    CollarSetupUiState.Working(stage.step)
                }

                is Stage.Checking -> {
                    CollarSetupUiState.Checking(
                        stage.collar,
                        stage.name,
                        stage.check,
                        stage.missing,
                        isWorn = nodes.any { it.node.num == stage.collar && it.wearer != null },
                        hasAnimals = animals.any { !it.archived },
                    )
                }
            }
    }

/** Where the setup is, with what the next step needs. */
private sealed interface Stage {
    data object Preparing : Stage

    data class Blocked(
        val reason: Readiness,
    ) : Stage

    data class Searching(
        val home: Readiness.Ready,
        val failure: AppError? = null,
    ) : Stage

    data class Visiting(
        val home: Readiness.Ready,
        val name: String,
    ) : Stage

    data class Reviewing(
        val home: Readiness.Ready,
        val collar: NodeSnapshot,
        val settings: AppSettings,
        val copies: List<CollarCopy>,
        /** What the user calls it now. */
        val name: String,
        val copy: CollarCopy? = null,
        val error: AppError? = null,
    ) : Stage {
        /** With the name of the [copy] too, or with the one that the collar has. */
        fun with(copy: CollarCopy?): Reviewing {
            val known = if (copy == null) collar.configuration.name?.long else copy.name
            return copy(copy = copy, name = known ?: name)
        }
    }

    data class Working(
        val step: WorkStep,
    ) : Stage

    data class Checking(
        val collar: NodeNum,
        val name: String,
        val check: CollarCheck,
        val missing: List<NodeChange>,
        val copy: CollarCopy?,
    ) : Stage
}

/** The node of the user, while the app can still go back without having written anything. */
private val Stage.home: Readiness.Ready?
    get() =
        when (this) {
            is Stage.Visiting -> home
            is Stage.Reviewing -> home
            else -> null
        }
