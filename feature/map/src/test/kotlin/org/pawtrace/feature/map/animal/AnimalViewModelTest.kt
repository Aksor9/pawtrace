package org.pawtrace.feature.map.animal

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandId
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.search.AnimalSearch
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.TestDispatcherProvider
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeHeadingSource
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class AnimalViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val clock = FakeClock(Samples.START)
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val settings = InMemorySettingsRepository()
    private val mesh = FakeMeshGateway()
    private val commands = InMemoryCommandRepository()
    private val intervals = InMemoryIntervalRepository()
    private val animals = AnimalRecords(subjects, nodes, positions, intervals, settings)
    private val scheduler =
        CommandScheduler(mesh, commands, intervals, settings, clock, MaskingLogger(SecretMasker()) {})
    private val collars = CollarControl(scheduler, commands, nodes, JsonHardwareRegistry(), clock)
    private val luna = Samples.subject("Luna")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() =
        AnimalViewModel(
            luna.id.value,
            AnimalSearch(
                SubjectStatusMonitor(animals, InMemoryAlertRepository(), settings, clock),
                SubjectTracks(subjects, positions, settings, clock),
                UserLocator(FakeLocationSource(), mesh, positions, FakeBatterySaver(), settings, clock),
                collars,
                mesh,
                settings,
                clock,
            ),
            collars,
            settings,
            FakeHeadingSource(),
            TestDispatcherProvider(dispatcher),
        )

    private fun onScreen(check: suspend TestScope.(AnimalViewModel) -> Unit) =
        runTest(dispatcher) {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(luna)
            nodes.update(Node(Samples.NODE, hwModel = "TRACKER_T1000_E"))
            nodes.assign(luna.id, Samples.NODE, clock.now())
            mesh.connect(GatewayTarget.Simulated("walk"), DefaultProtocolProfile.value)
            backgroundScope.launch { scheduler.run() }
            val model = viewModel()
            backgroundScope.launch { model.state.collect {} }
            check(model)
        }

    private val AnimalViewModel.content get() = state.value as AnimalUiState.Content

    @Test
    fun `a request goes to the collar of the animal, and its answer comes back`() =
        onScreen { model ->
            model.onEvent(AnimalUiEvent.PositionRequested)
            assertEquals(listOf(Samples.NODE), mesh.positionRequests)
            val command = CommandHandle(CommandId(1), Samples.NODE)
            mesh.events.emit(MeshEvent.CommandResult(command, CommandStatus.ANSWERED))
            assertEquals(
                CommandStatus.ANSWERED,
                model.content.sight.controls
                    ?.position
                    ?.record
                    ?.status,
            )
            assertNull(model.content.problem)
            model.onEvent(AnimalUiEvent.PositionRequested)
            assertEquals(
                AnimalProblem(AppError.CollarResting, AnimalUiEvent.PositionRequested),
                model.content.problem,
            )
            model.onEvent(AnimalUiEvent.RingRequested)
            assertNull(model.content.problem)
            assertEquals(1, mesh.texts.size)
        }

    @Test
    fun `without a collar there is nobody to ask`() =
        onScreen { model ->
            nodes.unassign(Samples.NODE, clock.now())
            assertNull(model.content.sight.controls)
            model.onEvent(AnimalUiEvent.PositionRequested)
            assertEquals(emptyList(), mesh.positionRequests)
        }

    @Test
    fun `it closes when the animal is gone`() =
        onScreen { model ->
            model.effects.test {
                expectNoEvents()
                subjects.delete(luna.id)
                assertEquals(AnimalUiEffect.Close, awaitItem())
            }
        }
}
