package org.pawtrace.core.domain.alert

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity

/**
 * The rules that the app comes with, for all the animals. Their numbers are those of the settings.
 *
 * The user can turn them off and change them, but not delete them, so a missing one is always one that this
 * version of the app has just brought.
 */
public object DefaultAlertRules {
    public val all: List<AlertRule> =
        listOf(
            AlertRule.LeashDistance(forOutings("leash")),
            AlertRule.StalePosition(forOutings("stale")),
            AlertRule.GatewayDisconnected(forOutings("gateway")),
            // Immobile comes with its evaluation, in S8-T07.
            AlertRule.LowBattery(RuleCommon(RuleId("battery"), Severity.INFO)),
        )

    private val ids = all.map { it.common.id }.toSet()

    /** Whether the user can delete the rule. */
    public fun contains(id: RuleId): Boolean = id in ids

    /** Without an outing, the animals are at home, where they can be away from the user and without signal. */
    private fun forOutings(id: String) = RuleCommon(RuleId(id), Severity.WARNING, outingOnly = true)
}

/** Stops at the first one that fails. */
public suspend fun AlertRepository.addMissingRules(defaults: List<AlertRule> = DefaultAlertRules.all): AppResult<Unit> {
    val known = rules.first().map { it.common.id }.toSet()
    return defaults
        .filter { it.common.id !in known }
        .fold<AlertRule, AppResult<Unit>>(AppResult.Ok(Unit)) { result, rule ->
            if (result is AppResult.Ok) saveRule(rule) else result
        }
}
