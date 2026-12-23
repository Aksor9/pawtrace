package org.pawtrace.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import org.jetbrains.kotlin.psi.KtStringTemplateExpression

/** Protocol UUIDs live only in the default protocol profile, so that a profile can replace them. */
class NoHardcodedUuid(
    config: Config,
) : Rule(config, "UUID literals belong in DefaultProtocolProfile.") {
    override fun visitStringTemplateExpression(expression: KtStringTemplateExpression) {
        super.visitStringTemplateExpression(expression)
        if (expression.containingKtFile.name.substringAfterLast('/') == ALLOWED_FILE) return
        if (UUID.containsMatchIn(expression.text)) {
            report(Finding(Entity.from(expression), "Read this UUID from ProtocolProfile."))
        }
    }

    private companion object {
        const val ALLOWED_FILE = "DefaultProtocolProfile.kt"
        val UUID = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
    }
}
