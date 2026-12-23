package org.pawtrace.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression

/** Time comes from the injected `Clock` port; only its adapter, `SystemClock`, may read the real clock. */
class NoSystemTime(
    config: Config,
) : Rule(config, "The system clock is read only by the SystemClock adapter.") {
    override fun visitDotQualifiedExpression(expression: KtDotQualifiedExpression) {
        super.visitDotQualifiedExpression(expression)
        if (expression.containingKtFile.name.substringAfterLast('/') == ALLOWED_FILE) return
        val call = expression.text.filterNot(Char::isWhitespace)
        if (FORBIDDEN.any { call == it || call.endsWith(".$it") }) {
            report(Finding(Entity.from(expression), "Use the injected Clock instead of $call."))
        }
    }

    private companion object {
        const val ALLOWED_FILE = "SystemClock.kt"
        val FORBIDDEN = setOf("System.currentTimeMillis()", "Instant.now()", "Clock.System.now()")
    }
}
