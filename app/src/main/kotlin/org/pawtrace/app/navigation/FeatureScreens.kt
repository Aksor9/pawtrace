package org.pawtrace.app.navigation

import androidx.compose.runtime.Composable
import org.pawtrace.feature.diagnostics.DiagnosticsRoute
import org.pawtrace.feature.gateways.GatewaysRoute
import org.pawtrace.feature.map.MapRoute

/** What each feature shows. A test can put something simpler in its place. */
internal class FeatureScreens(
    /** The main screen. It receives what the state of the connection opens, if there is anything. */
    val map: @Composable (onConnectionClick: (() -> Unit)?) -> Unit = { MapRoute(onConnectionClick = it) },
    val gateways: @Composable (onBack: () -> Unit) -> Unit = { GatewaysRoute(it) },
    val diagnostics: @Composable (onBack: () -> Unit) -> Unit = { DiagnosticsRoute(it) },
)
