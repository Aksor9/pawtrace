package org.pawtrace.feature.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.theme.Spacing

@Composable
internal fun Page(content: @Composable ColumnScope.() -> Unit) =
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(Spacing.Medium),
        Arrangement.spacedBy(Spacing.Medium),
        content = content,
    )

/** With rows that go from side to side, so the rest goes in an [Inset]. */
@Composable
internal fun Form(content: @Composable ColumnScope.() -> Unit) =
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(vertical = Spacing.Medium),
        Arrangement.spacedBy(Spacing.Medium),
        content = content,
    )

@Composable
internal fun Inset(content: @Composable ColumnScope.() -> Unit) =
    Column(
        Modifier.padding(horizontal = Spacing.Medium),
        Arrangement.spacedBy(Spacing.Medium),
        content = content,
    )

@Composable
internal fun Busy(text: String) =
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
