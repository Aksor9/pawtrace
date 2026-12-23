package org.pawtrace.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression

/** Visible text comes from string resources. Android Lint checks only XML, so this covers Compose. */
class NoHardcodedText(
    config: Config,
) : Rule(config, "Visible text belongs in strings.xml.") {
    override fun visitCallExpression(expression: KtCallExpression) {
        super.visitCallExpression(expression)
        val isText = expression.calleeExpression?.text?.endsWith("Text") == true
        expression.valueArguments.forEachIndexed { index, argument ->
            val name = argument.getArgumentName()?.asName?.asString()
            val visible = name in VISIBLE_ARGUMENTS || (isText && index == 0 && name == null)
            val literal = argument.getArgumentExpression() as? KtStringTemplateExpression
            if (visible && literal != null &&
                literal.entries.any { it.expression == null && it.text.any(Char::isLetter) }
            ) {
                report(Finding(Entity.from(literal), "Use stringResource() instead of a literal."))
            }
        }
    }

    private companion object {
        val VISIBLE_ARGUMENTS = setOf("text", "contentDescription")
    }
}
