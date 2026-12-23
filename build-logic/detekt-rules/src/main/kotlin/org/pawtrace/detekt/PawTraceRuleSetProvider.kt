package org.pawtrace.detekt

import dev.detekt.api.RuleSet
import dev.detekt.api.RuleSetId
import dev.detekt.api.RuleSetProvider

/** Rules that enforce the project principles detekt cannot know about (CLAUDE.md, "Reglas innegociables"). */
class PawTraceRuleSetProvider : RuleSetProvider {
    override val ruleSetId = RuleSetId("pawtrace")

    override fun instance(): RuleSet =
        RuleSet(ruleSetId, listOf(::NoHardcodedText, ::NoHardcodedUuid, ::NoSystemTime, ::NoMagicSettings))
}
