package org.pawtrace.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.psiUtil.parents

/** Numbers in the domain are configurable settings: their defaults live only in the `Defaults` object. */
class NoMagicSettings(
    config: Config,
) : Rule(config, "Numeric literals in the domain belong in Defaults.") {
    override fun visitConstantExpression(expression: KtConstantExpression) {
        super.visitConstantExpression(expression)
        val packageName = expression.containingKtFile.packageFqName.asString()
        if (packageName != DOMAIN && !packageName.startsWith("$DOMAIN.")) return
        val value =
            expression.text
                .replace("_", "")
                .trimEnd('L', 'f', 'F', 'u', 'U')
                .toDoubleOrNull()
        val isNumber = value != null || expression.text.startsWith("0x", ignoreCase = true)
        if (!isNumber || value == 0.0 || value == 1.0) return
        if (expression.parents.any { it is KtObjectDeclaration && it.name == "Defaults" }) return
        report(Finding(Entity.from(expression), "Move ${expression.text} to Defaults and read it from settings."))
    }

    private companion object {
        const val DOMAIN = "org.pawtrace.core.domain"
    }
}
