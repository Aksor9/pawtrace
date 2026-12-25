package org.pawtrace.feature.map.activity

import android.app.Application
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.activity.ActivityStats
import org.pawtrace.core.domain.activity.Climb
import org.pawtrace.core.domain.activity.DataQuality
import org.pawtrace.core.domain.activity.OutingActivity
import org.pawtrace.core.domain.activity.QualityLevel
import org.pawtrace.core.domain.activity.RouteBook
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.WeekStart
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.TestDispatcherProvider
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeTerrain
import org.pawtrace.core.testing.fake.InMemoryActivityRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.InMemoryUserTrackRepository
import org.pawtrace.feature.map.R
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** What an animal has done in all its outings (UJ-08). */
@RunWith(AndroidJUnit4::class)
class AnimalActivityTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()

    /** A Friday. */
    private val now = Instant.parse("2026-03-20T12:00:00Z")
    private val clock = FakeClock(now)
    private val subjects = InMemorySubjectRepository()
    private val positions = InMemoryPositionRepository(InMemoryNodeRepository())
    private val outings = InMemoryOutingRepository(positions)
    private val activities = InMemoryActivityRepository(outings)
    private val settings = InMemorySettingsRepository()
    private val nala = Samples.subject("Nala")
    private val opened = mutableListOf<OutingId>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val viewModel by lazy {
        val track = InMemoryUserTrackRepository(outings)
        AnimalActivityViewModel(
            nala.id.value,
            subjects,
            activities,
            RouteBook(outings, positions, track, subjects, FakeTerrain(), settings, clock),
            settings,
            clock,
            TestDispatcherProvider(UnconfinedTestDispatcher()),
        )
    }

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = app.getString(id, *args)

    private fun plural(
        @PluralsRes id: Int,
        count: Int,
    ) = app.resources.getQuantityString(id, count, count)

    private fun goOut(
        name: String,
        daysAgo: Int,
        stats: ActivityStats,
    ): Outing {
        val start = now - daysAgo.days
        val outing = Outing(OutingId(name), name, start, start + 2.hours, setOf(nala.id))
        runBlocking {
            outings.start(outing.copy(endedAt = null))
            outings.finish(outing.id, start + 2.hours)
            compute(stats)
        }
        return outing
    }

    private suspend fun compute(stats: ActivityStats) {
        val pending = activities.pending().first().single()
        activities.save(pending, OutingActivity(mapOf(nala.id to stats)))
    }

    private fun stats(
        km: Double,
        gainM: Double? = null,
        level: QualityLevel = QualityLevel.HIGH,
    ) = ActivityStats(
        km * 1_000,
        movingTime = 80.minutes,
        climb = gainM?.let { Climb(it, 0.0, 0.0, it) },
        quality = DataQuality(fixes = 100, level = level),
    )

    private fun open() {
        runBlocking {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(nala)
        }
        compose.setContent {
            PawTraceTheme { ActivityTab(nala.id, onOpenOuting = { opened += it }, viewModel) }
        }
        compose.waitForIdle()
    }

    private fun sees(vararg texts: String) {
        val all = texts.map { hasText(it) }.reduce { one, other -> one and other }
        compose.onNode(hasScrollAction()).performScrollToNode(all)
        compose.onNode(all).assertIsDisplayed()
    }

    private fun click(
        @StringRes name: Int,
    ) {
        compose.onNodeWithText(text(name)).performClick()
        compose.waitForIdle()
    }

    private fun step(
        @StringRes name: Int,
    ) {
        compose.onNodeWithContentDescription(text(name)).performClick()
        compose.waitForIdle()
    }

    private val periods get() = assertIs<AnimalActivityUiState.Content>(viewModel.state.value).periods

    @Test
    fun `without outings it says when there will be something`() {
        open()
        compose.onNodeWithText(text(R.string.activity_empty_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.activity_empty_text, "Nala")).assertIsDisplayed()
    }

    @Test
    fun `the totals of each week, month and year are there, one after another`() {
        goOut("Pineta", daysAgo = 25, stats(4.0))
        goOut("Bujaruelo", daysAgo = 8, stats(6.5, level = QualityLevel.LOW))
        goOut("Ordesa", daysAgo = 2, stats(8.3, gainM = 640.0))
        open()
        // From Monday 16 March.
        sees(text(R.string.activity_outings), "1")
        sees(text(R.string.activity_distance), "8.3")
        sees(text(R.string.activity_gain), "640 m")
        compose.onNodeWithContentDescription(text(R.string.activity_after)).assertIsNotEnabled()

        step(R.string.activity_before)
        sees(text(R.string.activity_distance), "6.5")
        compose.onAllNodesWithText(text(R.string.activity_gain)).assertCountEquals(0)
        sees(plural(R.plurals.activity_poor, 1))

        click(R.string.activity_month)
        sees("March 2026")
        sees(text(R.string.activity_outings), "2")
        sees(text(R.string.activity_distance), "14.8")
        sees(text(R.string.activity_moving), "2 h 40 min")
        click(R.string.activity_year)
        sees("2026")
        sees(text(R.string.activity_outings), "3")
        sees(text(R.string.activity_distance), "18.8")
    }

    @Test
    fun `the chart has a few periods, and goes on to those of before`() {
        goOut("Pineta", daysAgo = 7 * 20, stats(4.0))
        open()
        assertEquals(12, periods.shown.size)
        assertEquals(periods.chosen, periods.shown.last())
        assertNull(periods.after)
        val current = periods.shown
        repeat(11) { step(R.string.activity_before) }
        assertEquals(current, periods.shown, "The chart does not move under the finger")
        assertEquals(periods.chosen, periods.shown.first())
        step(R.string.activity_before)
        assertEquals(12, periods.shown.size)
        assertEquals(current.first().start, periods.after)
        repeat(8) { step(R.string.activity_before) }
        assertEquals(1, periods.chosen.outings)
        assertNull(periods.before)
        val start = assertNotNull(current.firstOrNull()).start
        viewModel.onEvent(AnimalActivityUiEvent.PeriodChosen(start))
        assertEquals(start, periods.chosen.start)
    }

    @Test
    fun `the week starts when the user says`() {
        // A Sunday.
        goOut("Pineta", daysAgo = 5, stats(4.0))
        open()
        assertEquals(0, periods.chosen.outings)
        runBlocking { settings.set(Defaults.STATS_WEEK_STARTS_ON, WeekStart.SUNDAY) }
        compose.waitForIdle()
        assertEquals(1, periods.chosen.outings)
    }

    @Test
    fun `each record leads to its outing, and another one takes its place if that is edited or deleted`() {
        goOut("Pineta", daysAgo = 25, stats(4.0, gainM = 900.0))
        val bujaruelo = goOut("Bujaruelo", daysAgo = 8, stats(6.5))
        val ordesa = goOut("Ordesa", daysAgo = 2, stats(8.3, gainM = 640.0))
        open()
        val longest = text(R.string.record_distance)
        sees(longest, "Ordesa", "8.3 km")
        sees(text(R.string.record_gain), "Pineta", "900 m")
        compose.onNode(hasText(longest)).performClick()
        assertEquals(listOf(ordesa.id), opened)

        // The end was in the car.
        runBlocking {
            outings.edit(ordesa.copy(cut = OutingCut(until = ordesa.startedAt + 1.hours)))
            compute(stats(5.0))
        }
        compose.waitForIdle()
        sees(longest, "Bujaruelo", "6.5 km")
        runBlocking { outings.delete(bujaruelo.id) }
        compose.waitForIdle()
        sees(longest, "Ordesa", "5 km")
        sees(text(R.string.activity_moving) + ": 1 h 20 min", "Pineta")
    }

    @Test
    fun `the way of each outing is that of the animal`() {
        val outing = Outing(OutingId("Ordesa"), "Ordesa", Samples.START, subjects = setOf(nala.id))
        runBlocking {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(nala)
            outings.start(outing)
            repeat(
                5,
            ) { positions.ingest(Samples.fix(it, subject = nala.id, packetId = it + 1L).copy(outingId = outing.id)) }
            assertEquals(5, assertNotNull(viewModel.routeIn(outing.id)).points.size)
            assertNull(viewModel.routeIn(OutingId("gone")))
        }
    }
}
