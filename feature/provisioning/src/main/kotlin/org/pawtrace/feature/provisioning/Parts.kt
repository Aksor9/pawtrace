package org.pawtrace.feature.provisioning

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.Warning
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.format.title
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.provisioning.NodeChange
import org.pawtrace.core.domain.provisioning.SetupPlan
import org.pawtrace.core.domain.provisioning.TemplateLimit
import org.pawtrace.core.domain.settings.NodeField

@Composable
internal fun Block(content: @Composable ColumnScope.() -> Unit) =
    Column(
        Modifier.padding(horizontal = Spacing.Medium).padding(bottom = Spacing.Small),
        Arrangement.spacedBy(Spacing.Medium),
        content = content,
    )

/** RF-PRV-02: nothing is written before the user has seen it. */
@Composable
internal fun Changes(plan: SetupPlan) =
    Block {
        Text(
            stringResource(plan.summary),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        plan.changes.forEach { Change(it, R.string.setup_before, R.string.setup_after) }
        plan.limits.forEach { Notice(stringResource(it.text)) }
        if (plan.changes.isNotEmpty()) {
            Text(stringResource(R.string.setup_rest), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

@get:StringRes
private val SetupPlan.summary: Int
    get() =
        when {
            isEmpty -> R.string.setup_writes_nothing
            changes.isEmpty() -> R.string.setup_nothing
            else -> R.string.setup_changes
        }

/** What the node did not keep after it restarted. */
@Composable
internal fun NotKept(changes: List<NodeChange>) {
    Notice(stringResource(R.string.setup_not_kept))
    changes.forEach { Change(it, R.string.setup_has, R.string.setup_wanted) }
}

@Composable
internal fun Change(
    change: NodeChange,
    @StringRes before: Int,
    @StringRes after: Int,
) = Column(Modifier.semantics(mergeDescendants = true) {}) {
    val wanted = text(change.after)
    val current = change.before?.let { text(it) } ?: stringResource(change.field.absence)
    Text(stringResource(change.field.title), style = MaterialTheme.typography.titleMedium)
    Text(
        // Two channels can have the same name, and the app never shows what makes them different.
        stringResource(
            before,
            if (current == wanted) stringResource(R.string.value_channel_other_key, current) else current,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(stringResource(after, wanted))
}

/** A new node has no region. About the rest, it is the app that does not know. */
private val NodeField.absence: Int
    get() = if (this == NodeField.REGION) R.string.value_none else R.string.value_unknown

private val TemplateLimit.text: Int
    get() =
        when (this) {
            TemplateLimit.NO_BUZZER -> R.string.limit_no_buzzer
            TemplateLimit.UNKNOWN_BUZZER -> R.string.limit_unknown_buzzer
            TemplateLimit.POSITION_FLAGS -> R.string.limit_position_flags
            TemplateLimit.ADMINISTRATORS -> R.string.limit_administrators
            TemplateLimit.OLD_ADMINISTRATORS -> R.string.limit_old_administrators
        }

@Composable
internal fun Busy(text: String) {
    Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    LinearProgressIndicator(Modifier.fillMaxWidth())
}

/** The cause, and what it means for the node. */
@Composable
internal fun Failure(
    @StringRes text: Int,
    error: AppError,
) = Warning(stringResource(R.string.setup_failure, stringResource(error.message), stringResource(text)))
