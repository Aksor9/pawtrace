package org.pawtrace.feature.navigate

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
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.device.Compass
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.interval.IntervalInputs
import org.pawtrace.core.domain.interval.IntervalKeeper
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandId
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.search.AnimalSearch
import org.pawtrace.core.domain.search.FoundAnimals
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Heading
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
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class NavigateViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val clock = FakeClock(Samples.START)
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val settings = InMemorySettingsRepository()
    private val mesh = FakeMeshGateway()
    private val commands = InMemoryCommandRepository()
    private val intervals = InMemoryIntervalRepository()
    private val alerts = InMemoryAlertRepository()
    private val headings = FakeHeadingSource()
    private val animals = AnimalRecords(subjects, nodes, positions, intervals, settings)
    private val scheduler =
        CommandScheduler(mesh, commands, intervals, settings, clock, MaskingLogger(SecretMasker()) {})
    private val inputs = IntervalInputs(animals, nodes, InMemoryOutingRepository(positions), settings)
    private val keeper = IntervalKeeper(inputs, intervals, scheduler, commands, mesh, clock)
    private val collars = CollarControl(scheduler, commands, nodes, JsonHardwareRegistry(), clock)
    private val luna = Samples.subject("Luna")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() =
        NavigateViewModel(
            luna.id.value,
            AnimalSearch(
                SubjectStatusMonitor(animals, alerts, settings, clock),
                SubjectTracks(subjects, positions, settings, clock),
                UserLocator(FakeLocationSource(), mesh, positions, FakeBatterySaver(), settings, clock),
                collars,
                mesh,
                settings,
                clock,
            ),
            collars,
            FoundAnimals(collars, keeper, alerts, clock),
            settings,
            headings,
            TestDispatcherProvider(dispatcher),
        )

    private fun onScreen(check: suspend TestScope.(NavigateViewModel) -> Unit) =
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

    private val NavigateViewModel.content get() = state.value as NavigateUiState.Content

    @Test
    fun `its orders go to the collar of the animal`() =
        onScreen { model ->
            model.onEvent(NavigateUiEvent.PositionRequested)
            assertEquals(listOf(Samples.NODE), mesh.positionRequests)
            model.onEvent(NavigateUiEvent.RingRequested)
            assertEquals(1, mesh.texts.size)
            assertNull(model.content.problem)
            val command = CommandHandle(CommandId(1), Samples.NODE)
            mesh.events.emit(MeshEvent.CommandResult(command, CommandStatus.ANSWERED))
            model.onEvent(NavigateUiEvent.PositionRequested)
            assertEquals(
                NavigateProblem(AppError.CollarResting, NavigateUiEvent.PositionRequested),
                model.content.problem,
            )
        }

    @Test
    fun `an animal that is found ends its search`() =
        onScreen { model ->
            keeper.startSearch(Samples.NODE)
            assertFalse(model.content.isFound)
            model.onEvent(NavigateUiEvent.Found)
            assertTrue(model.content.isFound)
            assertEquals(clock.now(), intervals.find(Samples.NODE).getOrNull()?.expiresAt)
        }

    @Test
    fun `the compass is on only while the screen is there`() =
        onScreen { model ->
            assertFalse(headings.isOn)
            model.compass.test {
                assertEquals(Compass.Starting, awaitItem())
                headings.deliver(Heading(20.0))
                assertEquals(Compass.Steady(Heading(20.0)), awaitItem())
            }
        }

    @Test
    fun `it closes when the animal is gone`() =
        onScreen { model ->
            model.effects.test {
                expectNoEvents()
                subjects.delete(luna.id)
                assertEquals(NavigateUiEffect.Close, awaitItem())
            }
        }
}
