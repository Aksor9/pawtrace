package org.pawtrace.feature.alerts

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.alert.addMissingRules
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.LeashReference
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.UserMarker
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeNotifier
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryPlaceRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.feature.alerts.list.AlertsRoute
import org.pawtrace.feature.alerts.list.AlertsViewModel
import org.pawtrace.feature.alerts.log.AlertLogRoute
import org.pawtrace.feature.alerts.log.AlertLogViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import org.pawtrace.core.designsystem.R as DesignR

/** The list and the log. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class AlertsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock = FakeClock(Samples.START)
    private val alerts = InMemoryAlertRepository()
    private val subjects = InMemorySubjectRepository()
    private val settings = InMemorySettingsRepository()
    private val notifier = FakeNotifier()
    private val farm = Geofence(GeofenceId("farm"), "Farm", Geofence.Shape.Circle(Samples.PLACE, 200.0))
    private val car = UserMarker(MarkerId("car"), "Red van", "car", Samples.PLACE)
    private val places = InMemoryPlaceRepository(listOf(farm), listOf(car))
    private val nala = Samples.subject("Nala")
    private val event =
        AlertEvent(
            AlertEventId("1"),
            RuleId("leash"),
            Severity.CRITICAL,
            Samples.START,
            nala.id,
            details = AlertDetails.Distance(distanceM = 1_200, limitM = 300),
        )

    private val opened = mutableListOf<String>()
    private val phone =
        object : PhoneSettings {
            override fun allowNotifications() {
                opened += "notifications"
            }

            override fun changeSound(severity: Severity) {
                opened += "sound $severity"
            }

            override fun allowLockScreen() {
                opened += "lock screen"
            }
        }

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = context.getString(id, *args)

    private fun open(repository: AlertRepository = alerts) {
        runBlocking {
            alerts.addMissingRules()
            subjects.saveSpecies(Samples.DOG)
            subjects.save(nala)
        }
        val viewModel = AlertsViewModel(repository, subjects, places, settings, notifier, clock)
        val links =
            AlertsLinks(
                onBack = {},
                onOpenRule = { opened += "rule ${it?.value}" },
                onOpenLog = { opened += "log" },
                onShowOnMap = { opened += "map ${it.value}" },
                phone,
            )
        compose.setContent { PawTraceTheme { AlertsRoute(links, viewModel = viewModel) } }
        compose.waitForIdle()
    }

    private fun scrollTo(text: String) = compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))

    private fun click(text: String) {
        scrollTo(text)
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun stored(): AlertEvent = runBlocking { alerts.events.first().single() }

    private fun rule(id: String): AlertRule = runBlocking { alerts.rules.first().single { it.common.id.value == id } }

    @Test
    fun `a rule says which place it is about`() {
        val common = RuleCommon(RuleId("own"), Severity.WARNING)
        runBlocking {
            alerts.saveRule(AlertRule.GeofenceCrossing(common, farm.id, GeofenceTrigger.EXIT))
            val fromCar = LeashReference.Marker(car.id)
            alerts.saveRule(AlertRule.LeashDistance(common.copy(id = RuleId("car")), reference = fromCar))
        }
        open()
        listOf(text(R.string.rule_leaves, "Farm"), text(R.string.rule_from, "Red van")).forEach {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(it, substring = true))
        }
    }

    @Test
    fun `an alert says what happens, and the user can answer it or see the animal`() {
        runBlocking { alerts.record(event) }
        open()
        compose.onNodeWithText("Nala is far away").assertIsDisplayed()
        compose.onNodeWithText("1.2 km from you. The limit is 300 m.").assertIsDisplayed()
        click(text(R.string.alert_map))
        assertEquals(listOf("map ${nala.id.value}"), opened)

        click(text(R.string.alert_snooze, "10 min"))
        assertEquals(clock.now() + 10.minutes, stored().snoozedUntil)
        compose.onNodeWithText(text(R.string.alert_snooze, "10 min")).assertDoesNotExist()

        click(text(R.string.alert_got_it))
        assertEquals(clock.now(), stored().acknowledgedAt)
        compose.onNodeWithText(text(R.string.alert_got_it)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.alerts_none)).assertDoesNotExist()
    }

    @Test
    fun `the switch turns off a rule, and the rest of the row opens it`() {
        open()
        compose.onNodeWithText(text(R.string.alerts_none)).assertIsDisplayed()
        val name = text(R.string.rule_leash)
        scrollTo(name)
        compose
            .onNode(hasContentDescription(name) and isToggleable())
            .assertIsOn()
            .performClick()
            .assertIsOff()
        assertEquals(false, rule("leash").common.enabled)
        assertEquals(emptyList(), opened)
        click(name)
        click(text(R.string.rule_add))
        click(text(R.string.log))
        assertEquals(listOf("rule leash", "rule null", "log"), opened)
    }

    @Test
    fun `each rule says its limit, for whom it is and when`() {
        open()
        val everyone = text(R.string.audience_everyone)
        scrollTo("300 m · $everyone · ${text(R.string.rule_in_outings)}")
        scrollTo("2 min · ${text(R.string.rule_in_outings)}")
        scrollTo("20% · $everyone · ${text(R.string.rule_always)}")
    }

    @Test
    fun `it says that the phone hides the alerts until it does not`() {
        notifier.allowed = false
        open()
        compose.onNodeWithText(text(R.string.alerts_blocked)).assertIsDisplayed()
        click(text(DesignR.string.action_allow_notifications))
        assertEquals(listOf("notifications"), opened)
    }

    @Test
    fun `the sound of each severity and the lock screen are in the settings of the phone`() {
        notifier.canCoverLockScreen = false
        open()
        click(text(R.string.severity_critical))
        scrollTo(text(R.string.lock_screen))
        compose.onNodeWithText(text(R.string.lock_screen_blocked)).assertDoesNotExist()
        click(text(R.string.lock_screen))
        assertEquals(true, runBlocking { settings.settings.first() }[Defaults.ALERT_CRITICAL_FULL_SCREEN])
        click(text(R.string.lock_screen_allow))
        assertEquals(listOf("sound CRITICAL", "lock screen"), opened)
    }

    @Test
    fun `an answer that could not be stored can be tried again`() {
        runBlocking { alerts.record(event) }
        val problem = AppError.Storage("full")
        var isFull = true
        val fragile =
            object : AlertRepository by alerts {
                override suspend fun acknowledge(
                    id: AlertEventId,
                    at: Instant,
                ) = if (isFull) AppResult.Err(problem) else this@AlertsTest.alerts.acknowledge(id, at)
            }
        open(fragile)
        click(text(R.string.alert_got_it))
        compose.onNodeWithText(text(problem.message)).assertIsDisplayed()
        assertNull(stored().acknowledgedAt)
        isFull = false
        compose.onNodeWithText(text(problem.suggestedAction.label)).performClick()
        compose.waitForIdle()
        assertEquals(clock.now(), stored().acknowledgedAt)
        compose.onNodeWithText(text(problem.message)).assertDoesNotExist()
    }

    @Test
    fun `the log tells how each alert ended`() {
        val gateway = AlertEvent(AlertEventId("2"), RuleId("gateway"), Severity.WARNING, Samples.START - 5.minutes)
        runBlocking {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(nala)
            alerts.record(event)
            alerts.record(gateway.copy(acknowledgedAt = Samples.START, resolvedAt = Samples.START))
        }
        val viewModel = AlertLogViewModel(alerts, subjects, settings, clock)
        compose.setContent { PawTraceTheme { AlertLogRoute({}, viewModel = viewModel) } }
        compose.onNodeWithText("Nala is far away", substring = true).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.alert_goes_on), substring = true).assertIsDisplayed()
        compose.onNodeWithText("No connection with your node", substring = true).assertIsDisplayed()
        compose.onNodeWithText("It ended", substring = true).assertIsDisplayed()
    }
}
