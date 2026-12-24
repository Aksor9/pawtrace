package org.pawtrace.feature.subjects.nodes

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.SubjectAvatar
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.component.Warning
import org.pawtrace.core.domain.nodes.KnownNode
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.SubjectOverrides
import org.pawtrace.feature.subjects.R
import kotlin.time.Duration
import kotlin.time.Instant
import org.pawtrace.core.designsystem.R as DesignR

/** A node as the screens show it now. */
@Immutable
data class NodeItem(
    val known: KnownNode,
    /** How long ago the gateway heard it. `null` if it never has. */
    val heardAgo: Duration? = null,
    val positionAge: Duration? = null,
    val isBatteryLow: Boolean = false,
)

internal fun KnownNode.toItem(
    now: Instant,
    global: AppSettings,
): NodeItem {
    val limits = EffectiveSubjectSettings(wearer?.overrides ?: SubjectOverrides(), species = null, global)
    return NodeItem(
        known = this,
        heardAgo = node.lastHeardAt?.let { (now - it).coerceAtLeast(Duration.ZERO) },
        positionAge = position?.let { (now - it.fixTime).coerceAtLeast(Duration.ZERO) },
        isBatteryLow = node.batteryPct.let { it != null && it <= limits.lowBatteryPct.value },
    )
}

/** Who wears it, or a sign of radio if it is nobody. */
@Composable
internal fun WearerAvatar(wearer: Subject?) =
    if (wearer == null) {
        val neutral = MaterialTheme.colorScheme.surfaceContainerHigh
        SubjectAvatar("", neutral, icon = painterResource(DesignR.drawable.ic_signal))
    } else {
        SubjectAvatar(
            wearer.name,
            Color(wearer.color.value),
            icon = SubjectIcons.painter(wearer.iconKey),
            photoUri = wearer.photoUri,
        )
    }

/** The key of a node has changed, and only the user can know if it is still theirs (SDD §15.2). */
@Composable
internal fun NewKeyWarning(
    known: KnownNode,
    onTrust: () -> Unit,
) = Warning(
    stringResource(R.string.key_changed, known.node.displayName, known.wearer?.name.orEmpty()),
    stringResource(R.string.key_trust),
    onTrust,
)

/** What a list says of a node, so that nobody puts their own node on an animal by mistake. */
@Composable
internal fun roleText(known: KnownNode): String =
    if (known.isGateway) stringResource(R.string.node_gateway) else wearerText(known.wearer)

@Composable
internal fun wearerText(wearer: Subject?): String =
    if (wearer == null) stringResource(R.string.node_unworn) else stringResource(R.string.node_worn, wearer.name)
