package org.pawtrace.feature.alerts

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.alert.DefaultAlertRules
import org.pawtrace.core.domain.alert.RuleAudience
import org.pawtrace.core.domain.alert.RuleDraft
import org.pawtrace.core.domain.alert.RuleNumber
import org.pawtrace.core.domain.alert.RuleProblem
import org.pawtrace.core.domain.alert.RuleType
import org.pawtrace.core.domain.device.NotificationAccess
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.UserMarker
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.alerts.list.ActiveAlert
import org.pawtrace.feature.alerts.list.AlertsScreen
import org.pawtrace.feature.alerts.list.AlertsUiState
import org.pawtrace.feature.alerts.list.RuleItem
import org.pawtrace.feature.alerts.log.AlertLogScreen
import org.pawtrace.feature.alerts.log.AlertLogUiState
import org.pawtrace.feature.alerts.log.PastAlert
import org.pawtrace.feature.alerts.rule.EditRuleScreen
import org.pawtrace.feature.alerts.rule.EditRuleUiState
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class AlertsScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val nala = Samples.subject("Nala")
    private val now = Samples.START + 5.minutes
    private val far =
        AlertEvent(
            AlertEventId("1"),
            RuleId("leash"),
            Severity.CRITICAL,
            Samples.START,
            nala.id,
            details = AlertDetails.Distance(distanceM = 1_200, limitM = 300),
        )
    private val quiet =
        AlertEvent(
            AlertEventId("2"),
            RuleId("stale"),
            Severity.WARNING,
            Samples.START - 2.hours,
            nala.id,
            acknowledgedAt = Samples.START - 1.hours,
            details = AlertDetails.Silence(Samples.START - 3.hours),
        )
    private val limits =
        mapOf(
            RuleType.LEASH to 300,
            RuleType.GATEWAY to 120,
            RuleType.BATTERY to 20,
            RuleType.IMMOBILE to 20,
        )
    private val loaded =
        AlertsUiState(
            isLoading = false,
            now = now,
            rules =
                DefaultAlertRules.all.map { rule ->
                    val type = RuleType.of(rule)
                    RuleItem(rule, type, limit = limits[type])
                },
        )
    private val phone =
        object : PhoneSettings {
            override fun allowNotifications() = Unit

            override fun changeSound(severity: Severity) = Unit

            override fun allowLockScreen() = Unit
        }

    private fun captureList(
        name: String,
        state: AlertsUiState,
        heightDp: Int = 640,
    ) = capture(name) {
        AlertsScreen(state, {}, AlertsLinks({}, {}, {}, {}, phone), Modifier.height(heightDp.dp))
    }

    private fun captureForm(
        name: String,
        form: EditRuleUiState,
    ) = capture(name) { EditRuleScreen(form, {}, {}, {}, {}, Modifier.height(1_200.dp)) }

    @Test
    fun alertsQuiet() = captureList("alerts-quiet", loaded, heightDp = 1_000)

    @Test
    fun alertsActive() =
        captureList("alerts-active", loaded.copy(active = listOf(ActiveAlert(far, "Nala"), ActiveAlert(quiet, "Nala"))))

    @Test
    fun alertsLoading() = captureList("alerts-loading", AlertsUiState())

    @Test
    fun alertsBlocked() =
        captureList(
            "alerts-blocked",
            loaded.copy(access = NotificationAccess(Severity.entries.toSet()), error = AppError.Storage("")),
        )

    @Test
    fun ruleLoading() = captureForm("rule-loading", EditRuleUiState.Loading)

    @Test
    fun ruleNew() = captureForm("rule-new", EditRuleUiState.Form(RuleDraft(RuleType.LEASH), id = null))

    private val farm = Geofence(GeofenceId("farm"), "Farm", Geofence.Shape.Circle(Samples.PLACE, 200.0))
    private val car = UserMarker(MarkerId("car"), "Red van", "car", Samples.PLACE)

    @Test
    fun ruleOfAZone() =
        captureForm(
            "rule-zone",
            EditRuleUiState.Form(
                RuleDraft(RuleType.ZONE),
                RuleId("own"),
                zones = listOf(farm),
                problems = setOf(RuleProblem.NO_ZONE),
            ),
        )

    @Test
    fun ruleOfImmobility() =
        captureForm("rule-immobile", EditRuleUiState.Form(RuleDraft(RuleType.IMMOBILE), RuleId("immobile")))

    @Test
    fun leashWithMarkers() =
        captureForm(
            "rule-leash-markers",
            EditRuleUiState.Form(RuleDraft(RuleType.LEASH, fallback = "car"), RuleId("own"), markers = listOf(car)),
        )

    @Test
    fun ruleWrong() =
        captureForm(
            "rule-wrong",
            EditRuleUiState.Form(
                RuleDraft(
                    RuleType.SPEED,
                    numbers = mapOf(RuleNumber.SPEED_KMH to 200),
                    audience = RuleAudience.SUBJECTS,
                ),
                RuleId("own"),
                subjects = listOf(nala, Samples.subject("Bimba")),
                problems = setOf(RuleProblem.NOBODY, RuleProblem.WRONG_NUMBER),
                error = AppError.Storage(""),
            ),
        )

    private fun captureLog(
        name: String,
        state: AlertLogUiState,
    ) = capture(name) { AlertLogScreen(state, {}, Modifier.height(640.dp)) }

    @Test
    fun logLoading() = captureLog("log-loading", AlertLogUiState())

    @Test
    fun logEmpty() = captureLog("log-empty", AlertLogUiState(isLoading = false))

    @Test
    fun log() {
        val ended = quiet.copy(resolvedAt = Samples.START - 1.hours)
        val alerts = listOf(PastAlert(far, "Nala"), PastAlert(ended, "Nala"))
        captureLog("log", AlertLogUiState(isLoading = false, alerts, now = now))
    }
}
