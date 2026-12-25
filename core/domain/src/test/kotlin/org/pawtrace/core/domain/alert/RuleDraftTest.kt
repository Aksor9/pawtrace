package org.pawtrace.core.domain.alert

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.AlertScope
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.LeashReference
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class RuleDraftTest {
    private val settings = AppSettings.DEFAULT
    private val id = RuleId("1")
    private val common =
        RuleCommon(
            id,
            Severity.CRITICAL,
            AlertScope.Subjects(setOf(SubjectId("luna"))),
            enabled = false,
            outingOnly = true,
            cooldown = 10.minutes,
        )

    @Test
    fun `what is not in the form stays as it was`() {
        val rules =
            listOf(
                AlertRule.LeashDistance(common, maxDistanceM = 500, LeashReference.Marker(MarkerId("car"))),
                AlertRule.LeashDistance(
                    common.copy(scope = AlertScope.Groups(setOf(GroupId("pack")))),
                    fallback = MarkerId("car"),
                ),
                AlertRule.GeofenceCrossing(common, GeofenceId("farm"), GeofenceTrigger.ENTER),
                AlertRule.StalePosition(common),
                AlertRule.LowBattery(common, thresholdPct = 30),
                AlertRule.GatewayDisconnected(common.copy(scope = AlertScope.Everyone), after = 45.seconds),
                AlertRule.Speed(common, thresholdKmh = 25, sustainedFor = 2.minutes),
                AlertRule.Immobile(common),
                AlertRule.Immobile(common, radiusM = 30, duration = 45.minutes, minDistanceFromUserM = 0),
            )
        rules.forEach { rule ->
            val draft = RuleDraft.of(rule)
            assertEquals(rule, draft.toRule(id, settings, old = rule))
            assertEquals(draft, Json.decodeFromString(Json.encodeToString(draft)))
        }
    }

    @Test
    fun `a new rule follows the settings`() {
        assertEquals(
            AlertRule.LeashDistance(RuleCommon(id, Severity.WARNING, outingOnly = true)),
            RuleDraft(RuleType.LEASH).toRule(id, settings),
        )
        assertEquals(
            AlertRule.Speed(RuleCommon(id, Severity.INFO, outingOnly = true), 15, 1.minutes),
            RuleDraft(RuleType.SPEED).toRule(id, settings),
        )
    }

    @Test
    fun `a rule of a zone needs one`() {
        val draft = RuleDraft(RuleType.ZONE)
        assertEquals(setOf(RuleProblem.NO_ZONE), draft.problems)
        assertNull(draft.toRule(id, settings))
        assertEquals(
            AlertRule.GeofenceCrossing(
                RuleCommon(id, Severity.WARNING, outingOnly = true),
                GeofenceId("farm"),
                GeofenceTrigger.EXIT,
            ),
            draft.copy(zone = "farm").toRule(id, settings),
        )
    }

    @Test
    fun `a leash from a marker does not need another one`() {
        val rule = RuleDraft(RuleType.LEASH, marker = "car", fallback = "hut").toRule(id, settings)
        assertEquals(
            AlertRule.LeashDistance(
                RuleCommon(id, Severity.WARNING, outingOnly = true),
                reference = LeashReference.Marker(MarkerId("car")),
            ),
            rule,
        )
    }

    @Test
    fun `a rule for some needs someone`() {
        val draft = RuleDraft(RuleType.LEASH, audience = RuleAudience.GROUPS, subjects = setOf("luna"))
        assertEquals(setOf(RuleProblem.NOBODY), draft.problems)
        assertNull(draft.toRule(id, settings))
        val fixed = draft.copy(audience = RuleAudience.SUBJECTS)
        assertEquals(AlertScope.Subjects(setOf(SubjectId("luna"))), fixed.toRule(id, settings)?.common?.scope)
        // The gateway is of everyone.
        assertEquals(emptySet(), draft.copy(type = RuleType.GATEWAY).problems)
        assertEquals(
            AlertScope.Everyone,
            draft
                .copy(type = RuleType.GATEWAY)
                .toRule(id, settings)
                ?.common
                ?.scope,
        )
    }

    @Test
    fun `a number has to be one that the setting accepts`() {
        val tooFar = Defaults.ALERT_LEASH_DISTANCE_M.range.last + 1
        val leash = RuleDraft(RuleType.LEASH, numbers = mapOf(RuleNumber.LEASH_M to tooFar))
        assertEquals(setOf(RuleProblem.WRONG_NUMBER), leash.problems)
        val speed = RuleDraft(RuleType.SPEED, numbers = mapOf(RuleNumber.SPEED_SEC to 0, RuleNumber.SPEED_KMH to 20))
        assertEquals(setOf(RuleNumber.SPEED_SEC), speed.wrongNumbers)
        assertNull(speed.toRule(id, settings))
        // Those of another type do not matter.
        assertEquals(emptySet(), speed.copy(type = RuleType.STALE).problems)
    }
}
