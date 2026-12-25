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
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandId
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.search.AnimalSearch
import org.pawtrace.core.domain.search.SearchRequest
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.TestDispatcherProvider
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeHeadingSource
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.SearchBench
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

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
    private val bench = SearchBench(subjects, nodes, positions, mesh, settings, clock)
    private val collars = CollarControl(bench.scheduler, bench.commands, nodes, JsonHardwareRegistry(), clock)
    private val luna = Samples.subject("Luna")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() =
        AnimalViewModel(
            luna.id.value,
            AnimalSearch(
                SubjectStatusMonitor(bench.animals, InMemoryAlertRepository(), settings, clock),
                SubjectTracks(subjects, positions, settings, clock),
                UserLocator(FakeLocationSource(), mesh, positions, FakeBatterySaver(), settings, clock),
                collars,
                mesh,
                settings,
                clock,
            ),
            collars,
            bench.assistant,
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
            backgroundScope.launch { bench.scheduler.run() }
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
    fun `the search starts when the user knows what it costs, and stops when they want`() =
        onScreen { model ->
            fun ask(request: SearchRequest) = model.onEvent(AnimalUiEvent.SearchRequested(request))
            ask(SearchRequest.Start(luna.id))
            assertEquals(luna.id, model.content.question?.target)
            assertNull(model.content.sight.status.searchLeft)
            ask(SearchRequest.Accept)
            assertNull(model.content.question)
            assertEquals(30.minutes, model.content.sight.status.searchLeft)
            ask(SearchRequest.Stop(luna.id))
            assertNull(model.content.sight.status.searchLeft)
        }

    @Test
    fun `a collar in a public channel cannot be faster, and the app says it before`() =
        onScreen { model ->
            assertFalse(model.content.sight.isChannelPublic)
            val info = GatewayInfo(NodeNum(9), "2.7.15", publicChannels = setOf(0))
            mesh.connectionState.value = ConnectionState.Ready(GatewayTarget.Simulated("walk"), info)
            assertTrue(model.content.sight.isChannelPublic)
            settings.set(Defaults.CMD_SEARCH_MODE_EXPLAINED, true)
            val request = AnimalUiEvent.SearchRequested(SearchRequest.Start(luna.id))
            model.onEvent(request)
            assertEquals(AnimalProblem(AppError.PublicChannel, request), model.content.problem)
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
