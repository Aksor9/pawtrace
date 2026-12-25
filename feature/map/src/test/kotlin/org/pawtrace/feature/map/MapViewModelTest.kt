package org.pawtrace.feature.map

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import app.cash.turbine.turbineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.activity.LiveActivity
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.map.MapLayer
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.nodes.NodeDirectory
import org.pawtrace.core.domain.search.SearchRequest
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Hand
import org.pawtrace.core.domain.tracking.GatewayMonitor
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.domain.tracking.UserPlaceSource
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.mapui.content.MapTap
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Heading
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.TestDispatcherProvider
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeHeadingSource
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.FakeTerrain
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPlaceRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.InMemoryTelemetryRepository
import org.pawtrace.core.testing.fake.InMemoryUserTrackRepository
import org.pawtrace.core.testing.fake.SearchBench
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class MapViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val clock = FakeClock(Samples.START)
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val settings = InMemorySettingsRepository()
    private val outings = InMemoryOutingRepository(positions)
    private val track = InMemoryUserTrackRepository(outings)
    private val regions = InMemoryMapRegionStore()
    private val gateway = FakeMeshGateway()
    private val telemetry = InMemoryTelemetryRepository()
    private val alerts = InMemoryAlertRepository()
    private val places = InMemoryPlaceRepository(listOf(farm), listOf(car))
    private val saver = FakeBatterySaver()
    private val locations = FakeLocationSource()
    private val headings = FakeHeadingSource()
    private val savedState = SavedStateHandle()
    private val bench = SearchBench(subjects, nodes, positions, gateway, settings, clock)

    private val luna = Samples.subject("Luna")
    private val kira = Samples.subject("Kira")
    private var packets = 0L

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() =
        MapViewModel(
            MapInputs(
                SubjectStatusMonitor(
                    bench.animals,
                    alerts,
                    settings,
                    clock,
                ),
                SubjectTracks(subjects, positions, settings, clock),
                GatewayMonitor(gateway, telemetry, settings),
                outings,
                LiveActivity(outings, positions, track, subjects, FakeTerrain(), settings, clock),
                regions,
                places,
                NodeDirectory(nodes, subjects, positions, gateway),
                alerts,
                settings,
                clock,
            ),
            UserLocator(locations, gateway, positions, saver, settings, clock),
            bench.assistant,
            headings,
            TestDispatcherProvider(dispatcher),
            savedState,
        )

    /** [distanceM] metres to the north of the sample place. */
    private fun place(distanceM: Double): LatLonE7 = Geodesy.destination(Samples.PLACE, 0.0, distanceM)

    private suspend fun heard(
        subject: Subject,
        distanceM: Double,
        minute: Int = 0,
        outing: OutingId? = null,
    ) {
        subjects.saveSpecies(Samples.DOG)
        subjects.save(subject)
        val fix = Samples.fix(minute, subject = subject.id, packetId = ++packets)
        positions.ingest(fix.copy(position = place(distanceM), outingId = outing))
    }

    /** With the gateway of the user. */
    private suspend fun nodeAt(distanceM: Double) {
        val info = GatewayInfo(NodeNum(9), "2.7.0", hasGps = true)
        gateway.connectionState.value = ConnectionState.Ready(GatewayTarget.Simulated("walk"), info)
        val fix = Samples.fix(minute = 0, node = info.nodeNum, packetId = ++packets)
        positions.ingest(fix.copy(position = place(distanceM), fixTime = clock.now()))
    }

    private suspend fun userAt(distanceM: Double) = locations.deliver(UserLocation(place(distanceM), clock.now(), 5.0))

    /** With someone looking at the screen, because otherwise nothing is computed. */
    private fun onScreen(check: suspend Screen.() -> Unit) =
        runTest(dispatcher) {
            turbineScope {
                val viewModel = viewModel()
                val states = viewModel.state.testIn(backgroundScope)
                val effects = viewModel.effects.testIn(backgroundScope)
                Screen(viewModel, states, effects, this@runTest).check()
                states.cancelAndIgnoreRemainingEvents()
                effects.cancelAndIgnoreRemainingEvents()
            }
        }

    private class Screen(
        val viewModel: MapViewModel,
        private val states: ReceiveTurbine<MapUiState>,
        private val effects: ReceiveTurbine<MapUiEffect>,
        private val scope: TestScope,
    ) {
        val state get() = viewModel.state.value

        val names get() = state.items.map { it.status.subject.name }

        fun on(event: MapUiEvent) = viewModel.onEvent(event)

        /** The last effect, without those that came before. */
        fun effect(): MapUiEffect = effects.expectMostRecentItem()

        /** Time goes on and nothing arrives. */
        fun tick() = scope.advanceTimeBy(1.minutes)

        fun assertNoEffect() = effects.expectNoEvents()

        fun ignore() = states.expectMostRecentItem()
    }

    @Test
    fun `it loads until the storage answers`() {
        assertEquals(SubjectsState.Loading, viewModel().state.value.subjects)
    }

    @Test
    fun `without animals it is empty`() =
        onScreen {
            assertEquals(SubjectsState.Ready(emptyList()), state.subjects)
        }

    @Test
    fun `it has the maps of the phone`() =
        onScreen {
            regions.save(offlineMap)
            assertEquals(listOf(offlineMap), state.maps)
        }

    @Test
    fun `the user turns off what is not needed, and it stays off`() =
        onScreen {
            heard(luna, distanceM = 500.0)
            heard(luna, distanceM = 550.0, minute = 1)
            regions.save(offlineMap)
            assertEquals(listOf(farm), state.zones)
            assertEquals(listOf(car), state.markers)
            assertEquals(1, state.tracks.size)
            assertEquals(MapLayer.entries.toSet() - MapLayer.NODES, state.layers)

            MapLayer.entries.forEach { on(MapUiEvent.LayerToggled(it, isOn = false)) }
            assertEquals(emptySet(), state.layers)
            assertEquals(emptyList(), state.zones)
            assertEquals(emptyList(), state.markers)
            assertEquals(emptyMap(), state.tracks)
            assertEquals(emptyList(), state.maps)
            assertEquals(
                "Luna",
                state.items
                    .single()
                    .status.subject.name,
            )
            viewModel().state.test { assertEquals(emptySet(), expectMostRecentItem().layers) }
        }

    @Test
    fun `the other nodes are those that no animal wears and spoke a while ago`() =
        onScreen {
            on(MapUiEvent.LayerToggled(MapLayer.NODES, isOn = true))
            nodeAt(100.0)
            val stranger = NodeNum(77)
            positions.ingest(Samples.fix(minute = 0, node = stranger, packetId = ++packets))
            assertEquals(listOf(Samples.PLACE), state.nodes.map { it.position })
            val limit = AppSettings.DEFAULT[Defaults.UI_NODES_HEARD_WITHIN_MIN].minutes
            clock.advanceBy(limit + 1.minutes)
            tick()
            assertEquals(emptyList(), state.nodes)
        }

    @Test
    fun `it says that a leash is not watching, while there are animals to watch`() =
        onScreen {
            val common = RuleCommon(RuleId("1"), Severity.WARNING, outingOnly = false)
            alerts.saveRule(AlertRule.LeashDistance(common))
            assertEquals(false, state.isLeashInactive)
            heard(luna, distanceM = 500.0)
            assertEquals(true, state.isLeashInactive)
            alerts.saveRule(AlertRule.LeashDistance(common, fallback = car.id))
            assertEquals(false, state.isLeashInactive)
            alerts.saveRule(AlertRule.LeashDistance(common))
            userAt(100.0)
            assertEquals(false, state.isLeashInactive)
        }

    @Test
    fun `it knows how far each animal is and in which direction`() =
        onScreen {
            heard(luna, distanceM = 500.0)
            assertNull(state.items.single().distanceM)
            userAt(100.0)
            val item = state.items.single()
            assertEquals(400.0, assertNotNull(item.distanceM), 0.5)
            assertEquals(0.0, assertNotNull(item.bearingDeg), 0.01)
        }

    @Test
    fun `an old position of the user gives no distances`() =
        onScreen {
            heard(luna, distanceM = 500.0)
            userAt(100.0)
            clock.advanceBy(3.minutes)
            tick()
            assertNull(state.user)
            assertNull(state.items.single().distanceM)
        }

    @Test
    fun `without the phone, it measures from the node`() =
        onScreen {
            heard(luna, distanceM = 500.0)
            locations.availability.value = LocationAvailability.NO_PERMISSION
            nodeAt(200.0)
            assertEquals(UserPlaceSource.GATEWAY, state.user?.source)
            assertEquals(300.0, assertNotNull(state.items.single().distanceM), 0.5)
            on(MapUiEvent.CenterOnMeClicked)
            assertEquals(MapUiEffect.CenterOn(place(200.0)), effect())
            // From there the user can give the permission, although there is a position.
            on(MapUiEvent.UserSourceClicked)
            assertEquals(MapUiEffect.AskForLocation, effect())
            locations.availability.value = LocationAvailability.TURNED_OFF
            on(MapUiEvent.UserSourceClicked)
            assertEquals(MapUiEffect.LocationIsOff, effect())
            locations.availability.value = LocationAvailability.AVAILABLE
            on(MapUiEvent.UserSourceClicked)
            assertEquals(MapUiEffect.CenterOn(place(200.0)), effect())
        }

    @Test
    fun `a notification can name an animal before its position is read`() =
        onScreen {
            on(MapUiEvent.SubjectClicked(luna.id))
            assertEquals(MapUiEffect.CloseList, effect())
            heard(kira, distanceM = 100.0)
            assertNoEffect()
            heard(luna, distanceM = 500.0)
            assertEquals(MapUiEffect.CenterOn(place(500.0)), effect())
            assertEquals(luna.id, state.choices.selected)
            // Only once.
            heard(luna, distanceM = 600.0, minute = 1)
            assertNoEffect()
        }

    @Test
    fun `the user chooses the order`() =
        onScreen {
            heard(luna, distanceM = 500.0, minute = 0)
            heard(kira, distanceM = 900.0, minute = -5)
            heard(Samples.subject("Bimba"), distanceM = 700.0, minute = -2)
            userAt(0.0)
            assertEquals(listOf("Luna", "Bimba", "Kira"), names)
            on(MapUiEvent.SortChosen(SubjectSort.OLDEST))
            assertEquals(listOf("Kira", "Bimba", "Luna"), names)
            on(MapUiEvent.SortChosen(SubjectSort.NAME))
            assertEquals(listOf("Bimba", "Kira", "Luna"), names)
        }

    @Test
    fun `the worst animal is apart from the order`() =
        onScreen {
            heard(luna, distanceM = 500.0)
            heard(kira, distanceM = 900.0, minute = -10)
            userAt(0.0)
            val ready = state.subjects as SubjectsState.Ready
            assertEquals(
                "Luna",
                ready.items
                    .first()
                    .status.subject.name,
            )
            assertEquals("Kira" to Freshness.STALE, ready.worst?.status?.run { subject.name to freshness })
        }

    @Test
    fun `it shows every animal until the user moves the map`() =
        onScreen {
            heard(luna, distanceM = 500.0)
            assertEquals(MapUiEffect.Fit(listOf(place(500.0))), effect())
            heard(kira, distanceM = 900.0)
            assertEquals(setOf(place(500.0), place(900.0)), (effect() as MapUiEffect.Fit).positions.toSet())
            heard(luna, distanceM = 510.0, minute = 1)
            assertNoEffect()
            on(MapUiEvent.MapMoved)
            heard(Samples.subject("Bimba"), distanceM = 700.0)
            assertNoEffect()
        }

    @Test
    fun `touching a row centres the animal and shows its card`() =
        onScreen {
            heard(luna, distanceM = 500.0)
            on(MapUiEvent.SubjectClicked(luna.id))
            assertEquals(MapUiEffect.CenterOn(place(500.0)), effect())
            assertEquals(luna.id, state.selected?.id)
            on(MapUiEvent.CardClosed)
            assertNull(state.selected)
        }

    @Test
    fun `the second touch of a marker opens the sheet of its animal`() =
        onScreen {
            heard(luna, distanceM = 500.0)
            effect()
            val touch = MapUiEvent.MapTapped(MapTap.OnSubject(luna.id))
            on(touch)
            assertEquals(luna.id, state.selected?.id)
            assertNoEffect()
            on(touch)
            assertEquals(MapUiEffect.OpenAnimal(luna.id), effect())
            on(MapUiEvent.MapTapped(MapTap.OnGround(Samples.PLACE)))
            assertNull(state.selected)
        }

    @Test
    fun `a group opens in the map only if there is a zoom that separates it`() =
        onScreen {
            heard(luna, distanceM = 500.0)
            heard(kira, distanceM = 560.0)
            val touch = MapUiEvent.MapTapped(MapTap.OnGroup(listOf(luna.id, kira.id)))
            on(touch)
            assertEquals(setOf(place(500.0), place(560.0)), (effect() as MapUiEffect.Expand).positions.toSet())
            heard(kira, distanceM = 505.0, minute = 1)
            on(touch)
            assertEquals(MapUiEffect.OpenList, effect())
        }

    @Test
    fun `the map follows an animal until the user moves it`() =
        onScreen {
            heard(luna, distanceM = 500.0)
            on(MapUiEvent.FollowToggled(luna.id))
            assertEquals(MapUiEffect.CenterOn(place(500.0)), effect())
            assertEquals(luna.id, state.choices.followed)
            heard(luna, distanceM = 550.0, minute = 1)
            assertEquals(MapUiEffect.KeepOn(place(550.0)), effect())
            on(MapUiEvent.MapMoved)
            assertNull(state.choices.followed)
            heard(luna, distanceM = 600.0, minute = 2)
            assertNoEffect()
        }

    @Test
    fun `following can be turned off with the same button`() =
        onScreen {
            heard(luna, distanceM = 500.0)
            repeat(2) { on(MapUiEvent.FollowToggled(luna.id)) }
            assertNull(state.choices.followed)
        }

    @Test
    fun `centre on me does what is possible`() =
        onScreen {
            locations.availability.value = LocationAvailability.NO_PERMISSION
            on(MapUiEvent.CenterOnMeClicked)
            assertEquals(MapUiEffect.AskForLocation, effect())
            locations.availability.value = LocationAvailability.TURNED_OFF
            on(MapUiEvent.CenterOnMeClicked)
            assertEquals(MapUiEffect.LocationIsOff, effect())
            locations.availability.value = LocationAvailability.AVAILABLE
            on(MapUiEvent.CenterOnMeClicked)
            assertEquals(MapUiEffect.LocationIsUnknown, effect())
            userAt(100.0)
            on(MapUiEvent.CenterOnMeClicked)
            assertEquals(MapUiEffect.CenterOn(place(100.0)), effect())
        }

    @Test
    fun `see all includes the user`() =
        onScreen {
            heard(luna, distanceM = 500.0)
            userAt(100.0)
            on(MapUiEvent.FitAllClicked)
            assertEquals(MapUiEffect.Fit(listOf(place(500.0), place(100.0))), effect())
        }

    @Test
    fun `it explains the location until the user answers`() =
        onScreen {
            locations.availability.value = LocationAvailability.NO_PERMISSION
            assertEquals(false, state.explainsLocation, "Without animals there is nothing to measure")
            heard(luna, distanceM = 500.0)
            assertTrue(state.explainsLocation)
            on(MapUiEvent.LocationDeclined)
            assertEquals(false, state.explainsLocation)
        }

    @Test
    fun `it says how long the outing lasts and how the connection is`() =
        onScreen {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(luna)
            outings.start(Outing(OutingId("1"), "Outing", Samples.START, subjects = setOf(luna.id)))
            clock.advanceBy(5.minutes)
            gateway.connectionState.value = ConnectionState.Scanning
            assertEquals(5.minutes, state.outingDuration)
            assertEquals(ConnectionState.Scanning, state.gateway.connection)
        }

    /** RF-EST-05. */
    @Test
    fun `during an outing it says how far each animal has gone`() =
        onScreen {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(luna)
            assertNull(state.items.single().coveredM)
            val walk = Outing(OutingId("1"), "Outing", Samples.START, subjects = setOf(luna.id))
            outings.start(walk)
            heard(luna, distanceM = 500.0, minute = 0, walk.id)
            assertNull(state.items.single().coveredM)
            heard(luna, distanceM = 600.0, minute = 1, walk.id)
            assertEquals(100.0, assertNotNull(state.items.single().coveredM), absoluteTolerance = 0.5)
            heard(luna, distanceM = 550.0, minute = 2, walk.id)
            assertEquals(150.0, assertNotNull(state.items.single().coveredM), absoluteTolerance = 0.5)
        }

    @Test
    fun `the settings of the user are applied`() =
        onScreen {
            settings.set(Defaults.UI_DOMINANT_HAND, Hand.LEFT)
            assertEquals(Hand.LEFT, state.hand)
            assertFalse(state.keepsScreenOn)
            settings.set(Defaults.UI_KEEP_SCREEN_ON, true)
            assertTrue(state.keepsScreenOn)
        }

    @Test
    fun `the choices survive the death of the process`() =
        onScreen {
            heard(luna, distanceM = 500.0)
            on(MapUiEvent.SortChosen(SubjectSort.NAME))
            on(MapUiEvent.FollowToggled(luna.id))
            on(MapUiEvent.SubjectClicked(luna.id))
            val reborn = viewModel()
            reborn.state.test {
                assertEquals(state.choices, expectMostRecentItem().choices)
            }
        }

    @Test
    fun `the sensors are off when nobody looks`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.heading.test {
                    assertTrue(locations.isOn && headings.isOn)
                    headings.deliver(Heading(90.0))
                    assertEquals(Heading(90.0), expectMostRecentItem())
                }
                cancelAndIgnoreRemainingEvents()
            }
            testScheduler.advanceTimeBy(1.minutes)
            assertTrue(!locations.isOn && !headings.isOn)
        }

    @Test
    fun `a search for all goes on until the last one ends`() =
        runTest(dispatcher) {
            listOf(luna, kira).forEach { heard(it, distanceM = 100.0) }
            val model = viewModel()
            backgroundScope.launch { model.state.collect {} }
            assertFalse(model.state.value.canSearch, "Nobody wears a collar")
            model.effects.test {
                skipItems(1)
                model.onEvent(MapUiEvent.SearchRequested(SearchRequest.Start(luna.id)))
                assertEquals(MapUiEffect.ShowError(AppError.NotFound("collar")), awaitItem())

                nodes.assign(luna.id, Samples.NODE, clock.now())
                val other = Node(NodeNum(Samples.NODE.value + 1))
                nodes.update(other)
                nodes.assign(kira.id, other.num, clock.now())
                assertTrue(model.state.value.canSearch)
                model.onEvent(MapUiEvent.SearchRequested(SearchRequest.Start(luna.id)))
                assertEquals(
                    luna.id,
                    model.state.value.question
                        ?.target,
                )
                model.onEvent(MapUiEvent.SearchRequested(SearchRequest.Accept))
                assertNull(model.state.value.question)
                clock.advanceBy(10.minutes)
                model.onEvent(MapUiEvent.SearchRequested(SearchRequest.Start(kira.id)))
                assertEquals(30.minutes, model.state.value.searchLeft)
                assertFalse(model.state.value.canSearch)
                model.onEvent(MapUiEvent.SearchRequested(SearchRequest.Stop()))
                assertNull(model.state.value.searchLeft)
            }
        }
}
