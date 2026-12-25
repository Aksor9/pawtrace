package org.pawtrace.feature.provisioning

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.hardware.HardwareCapabilities
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.provisioning.NodeSnapshot
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.provisioning.SetupPlan
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.feature.provisioning.setup.NodeSetupLinks
import org.pawtrace.feature.provisioning.setup.NodeSetupScreen
import org.pawtrace.feature.provisioning.setup.NodeSetupUiState
import org.pawtrace.feature.provisioning.setup.SetupProgress
import org.pawtrace.feature.provisioning.template.EditTemplateScreen
import org.pawtrace.feature.provisioning.template.EditTemplateUiState

class ProvisioningScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val fromTheShop =
        NodeConfiguration(
            role = NodeRole.CLIENT,
            positionBroadcastSec = 900,
            gpsUpdateSec = 120,
            smartBroadcast = true,
            positionFlags = setOf(PositionFlag.ALTITUDE, PositionFlag.DOP),
            deviceTelemetrySec = Int.MAX_VALUE,
            externalNotificationBell = false,
        )
    private val content =
        NodeSetupUiState.Content(
            name = "Luna's collar",
            model = "SenseCAP T1000-E",
            template = NodeTemplate.TRACKER,
            plan = plan(fromTheShop),
        )

    private fun plan(configuration: NodeConfiguration): SetupPlan {
        val node = NodeSnapshot(GatewayInfo(NodeNum(7), "2.7.0"), configuration, HardwareCapabilities.CONSERVATIVE)
        return SetupPlan.of(NodeTemplate.TRACKER, AppSettings.DEFAULT, node)
    }

    private fun captureSetup(
        name: String,
        state: NodeSetupUiState,
        height: Int = 760,
    ) = capture(name) {
        NodeSetupScreen(state, {}, NodeSetupLinks({}, {}, {}), Modifier.height(height.dp))
    }

    @Test
    fun loading() = captureSetup("setup-loading", NodeSetupUiState.Loading)

    @Test
    fun empty() = captureSetup("setup-empty", NodeSetupUiState.NotConnected)

    @Test
    fun error() = captureSetup("setup-error", NodeSetupUiState.Unread(AppError.Timeout("node configuration")))

    @Test
    fun content() = captureSetup("setup-content", content, height = 1500)

    @Test
    fun failed() = captureSetup("setup-failed", content.copy(progress = SetupProgress.Failed(AppError.Timeout("node"))))

    @Test
    fun notKept() {
        val kept = plan(fromTheShop.updatedWith(content.plan.values).copy(positionBroadcastSec = 3600))
        captureSetup(
            "setup-not-kept",
            content.copy(plan = kept, isChannelPublic = true, progress = SetupProgress.Done),
        )
    }

    @Test
    fun template() =
        capture("template") {
            EditTemplateScreen(
                EditTemplateUiState(NodeTemplate.TRACKER, AppSettings.DEFAULT),
                {},
                {},
                Modifier.height(2200.dp),
            )
        }
}
