package org.pawtrace.feature.alerts

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.alert.addMissingRules
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.AlertScope
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.LeashReference
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectGroup
import org.pawtrace.core.model.UserMarker
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryPlaceRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.feature.alerts.rule.EditRuleRoute
import org.pawtrace.feature.alerts.rule.EditRuleViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.pawtrace.core.designsystem.R as DesignR

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class EditRuleTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val alerts = InMemoryAlertRepository()
    private val subjects = InMemorySubjectRepository()
    private val saved = SavedStateHandle()
    private val nala = Samples.subject("Nala")
    private val farm = Geofence(GeofenceId("farm"), "Farm", Geofence.Shape.Circle(Samples.PLACE, 200.0))
    private val car = UserMarker(MarkerId("car"), "Red van", "car", Samples.PLACE)
    private val hut = UserMarker(MarkerId("hut"), "Hut", "shelter", Samples.PLACE)
    private val places = InMemoryPlaceRepository()
    private var closed = 0
    private var newZones = 0

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = context.getString(id, *args)

    private fun open(id: String?) {
        runBlocking {
            alerts.addMissingRules()
            subjects.saveSpecies(Samples.DOG)
            subjects.save(nala)
            subjects.save(Samples.subject("Bimba"))
        }
        val viewModel = EditRuleViewModel(id, saved, alerts, InMemorySettingsRepository(), subjects, places)
        compose.setContent {
            PawTraceTheme { EditRuleRoute(id?.let(::RuleId), { newZones++ }, { closed++ }, viewModel = viewModel) }
        }
        compose.waitForIdle()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun save() {
        compose.onNodeWithText(text(R.string.rule_save)).performClick()
        compose.waitForIdle()
    }

    private fun clickInDialog(text: String) {
        compose.onNode(hasText(text) and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
    }

    private fun write(
        @StringRes field: Int,
        value: String,
    ) = compose.onNode(hasSetTextAction() and hasText(text(field))).performScrollTo().performTextReplacement(value)

    private fun rules(): List<AlertRule> = runBlocking { alerts.rules.first() }

    private fun rule(id: String) = rules().single { it.common.id.value == id }

    @Test
    fun `a new rule is of any type and for the chosen animals`() {
        open(id = null)
        click(text(R.string.rule_speed))
        write(DesignR.string.measure_kmh, "20")
        click(text(R.string.audience_subjects))
        save()
        compose.onNodeWithText(text(R.string.rule_nobody)).performScrollTo().assertIsDisplayed()
        assertEquals(0, closed)
        click("Nala")
        click(text(R.string.rule_outing_only))
        save()
        assertEquals(1, closed)
        val new = assertIs<AlertRule.Speed>(rules().last())
        assertEquals(20, new.thresholdKmh)
        assertEquals(60.seconds, new.sustainedFor)
        assertEquals(AlertScope.Subjects(setOf(nala.id)), new.common.scope)
        assertEquals(false, new.common.outingOnly)
        assertEquals(Severity.INFO, new.common.severity)
    }

    @Test
    fun `an own limit has to be possible, and an empty one follows the settings`() {
        open("leash")
        write(DesignR.string.measure_meters, "5")
        save()
        assertEquals(0, closed)
        write(DesignR.string.measure_meters, "500")
        save()
        assertEquals(1, closed)
        assertEquals(500, assertIs<AlertRule.LeashDistance>(rule("leash")).maxDistanceM)

        write(DesignR.string.measure_meters, "")
        save()
        assertEquals(null, assertIs<AlertRule.LeashDistance>(rule("leash")).maxDistanceM)
    }

    @Test
    fun `each number of a rule is written on its own`() {
        open("immobile")
        write(DesignR.string.measure_minutes, "45")
        // First the radius and then the distance from the user, which can be none.
        val meters = compose.onAllNodes(hasSetTextAction() and hasText(text(DesignR.string.measure_meters)))
        meters[0].performScrollTo().performTextReplacement("300")
        meters[1].performScrollTo().performTextReplacement("0")
        save()
        assertEquals(0, closed)
        meters[0].performScrollTo().performTextReplacement("30")
        save()
        assertEquals(1, closed)
        val rule = assertIs<AlertRule.Immobile>(rule("immobile"))
        assertEquals(45.minutes, rule.duration)
        assertEquals(30 to 0, rule.radiusM to rule.minDistanceFromUserM)
    }

    @Test
    fun `a zone has to exist before its alert`() {
        open(id = null)
        click(text(R.string.rule_zone))
        save()
        compose.onNodeWithText(text(R.string.zone_missing)).performScrollTo().assertIsDisplayed()
        click(text(R.string.zone_draw))
        assertEquals(1, newZones)

        runBlocking { places.saveGeofences(listOf(farm)) }
        click("Farm")
        click(text(R.string.zone_enter))
        save()
        assertEquals(1, closed)
        val new = assertIs<AlertRule.GeofenceCrossing>(rules().last())
        assertEquals(farm.id to GeofenceTrigger.ENTER, new.geofenceId to new.trigger)
        assertEquals(Severity.WARNING, new.common.severity)
    }

    @Test
    fun `a leash measures from the user or from a marker`() {
        open("leash")
        compose.onNodeWithText(text(R.string.leash_from)).assertDoesNotExist()
        runBlocking { listOf(car, hut).forEach { places.saveMarker(it) } }
        compose.waitForIdle()
        // The first is to measure always from there, and the second only while nobody knows where the user is.
        compose
            .onAllNodesWithText("Hut")[1]
            .performScrollTo()
            .performClick()
        save()
        assertEquals(hut.id, assertIs<AlertRule.LeashDistance>(rule("leash")).fallback)
        compose
            .onAllNodesWithText("Red van")[0]
            .performScrollTo()
            .performClick()
        compose.onNodeWithText(text(R.string.leash_fallback)).assertDoesNotExist()
        save()
        val leash = assertIs<AlertRule.LeashDistance>(rule("leash"))
        assertEquals(LeashReference.Marker(car.id), leash.reference)
        assertEquals(null, leash.fallback)
    }

    @Test
    fun `the gateway is not about any animal, and its severity can change`() {
        open("gateway")
        compose.onNodeWithText(text(R.string.rule_whom)).assertDoesNotExist()
        compose
            .onNode(hasText(text(R.string.severity_warning)) and isSelectable())
            .performScrollTo()
            .assertIsSelected()
        click(text(R.string.severity_critical))
        save()
        assertEquals(Severity.CRITICAL, rule("gateway").common.severity)
    }

    @Test
    fun `leaving with changes asks first`() {
        open("stale")
        click(text(R.string.severity_critical))
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        clickInDialog(text(R.string.rule_keep_editing))
        assertEquals(0, closed)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        clickInDialog(text(R.string.rule_discard))
        assertEquals(1, closed)
        assertEquals(Severity.WARNING, rule("stale").common.severity)
    }

    @Test
    fun `only the rules of the user can be deleted`() {
        runBlocking {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(nala)
            subjects.saveGroup(SubjectGroup(GroupId("pack"), "Pack", setOf(nala.id)))
            val common = RuleCommon(RuleId("own"), Severity.INFO, AlertScope.Groups(setOf(GroupId("pack"))))
            alerts.saveRule(AlertRule.LowBattery(common, thresholdPct = 40))
        }
        open("own")
        compose.onNodeWithText("Pack").performScrollTo().assertIsDisplayed()
        click(text(R.string.rule_delete))
        clickInDialog(text(R.string.rule_delete))
        assertEquals(1, closed)
        assertEquals(emptyList(), rules().filter { it.common.id.value == "own" })
    }

    @Test
    fun `a rule that comes with the app cannot be deleted`() {
        open("battery")
        compose.onNodeWithText(text(R.string.rule_battery_help)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.rule_delete)).assertDoesNotExist()
    }

    @Test
    fun `a rule that is gone closes its form`() {
        open("gone")
        assertEquals(1, closed)
    }
}
