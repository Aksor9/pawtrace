package org.pawtrace.feature.provisioning

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.hardware.HardwareCapabilities
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.provisioning.NodeSnapshot
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.provisioning.SetupPlan
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.NetworkMode
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.feature.provisioning.group.GroupChannelLinks
import org.pawtrace.feature.provisioning.group.GroupChannelScreen
import org.pawtrace.feature.provisioning.group.GroupChannelUiState
import org.pawtrace.feature.provisioning.setup.NodeSetupLinks
import org.pawtrace.feature.provisioning.setup.NodeSetupScreen
import org.pawtrace.feature.provisioning.setup.NodeSetupUiState
import org.pawtrace.feature.provisioning.setup.RegionChoice
import org.pawtrace.feature.provisioning.setup.SetupProgress
import org.pawtrace.feature.provisioning.template.EditTemplateScreen
import org.pawtrace.feature.provisioning.template.EditTemplateUiState

class ProvisioningScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val group = GroupChannel("Animals", Secret(ByteArray(32) { (it * 37).toByte() }))
    private val fromTheShop =
        NodeConfiguration(
            mainChannel = NodeChannel("LongFast", Secret(byteArrayOf(1)), isPublic = true, positionPrecisionBits = 13),
            positionInOtherChannels = false,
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
            hasGroup = true,
        )

    private fun plan(
        configuration: NodeConfiguration,
        template: NodeTemplate = NodeTemplate.TRACKER,
    ): SetupPlan {
        val node =
            NodeSnapshot(
                GatewayInfo(NodeNum(7), "2.7.0"),
                configuration,
                HardwareCapabilities.CONSERVATIVE,
                NodePin("482913"),
            )
        return SetupPlan.of(template, AppSettings.DEFAULT, node, group)
    }

    private fun captureSetup(
        name: String,
        state: NodeSetupUiState,
        height: Int = 760,
    ) = capture(name) {
        NodeSetupScreen(state, {}, NodeSetupLinks({}, {}, {}, {}), Modifier.height(height.dp))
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
    fun ownNode() {
        val plan = plan(fromTheShop, NodeTemplate.GATEWAY)
        captureSetup(
            "setup-own-node",
            content.copy("My node", "T-Beam Supreme", NodeTemplate.GATEWAY, plan, leavesCollarsBehind = true),
            height = 1300,
        )
    }

    @Test
    fun done() {
        val kept = plan(fromTheShop.updatedWith(content.plan.values))
        captureSetup("setup-done", content.copy(plan = kept, progress = SetupProgress.Done))
    }

    @Test
    fun withoutGroup() = captureSetup("setup-no-group", content.copy(hasGroup = false))

    @Test
    fun withoutRegion() =
        captureSetup(
            "setup-no-region",
            content.copy(region = RegionChoice(DefaultProtocolProfile.value.regions)),
        )

    private fun captureGroup(
        name: String,
        state: GroupChannelUiState,
        height: Int = 760,
    ) = capture(name) {
        GroupChannelScreen(state, {}, {}, GroupChannelLinks({}, {}, {}, {}), Modifier.height(height.dp))
    }

    @Test
    fun groupLoading() = captureGroup("group-loading", GroupChannelUiState.Loading)

    @Test
    fun groupError() = captureGroup("group-error", GroupChannelUiState.Failed(AppError.Storage("read secret")))

    @Test
    fun groupEmpty() =
        captureGroup(
            "group-empty",
            GroupChannelUiState.New("Animals", isNameValid = true, channelOfNode = "Mountain"),
            height = 900,
        )

    @Test
    fun groupContent() =
        captureGroup("group-content", GroupChannelUiState.Ready(group.name, NetworkMode.SHARED), height = 1100)

    @Test
    fun groupKey() =
        captureGroup("group-key", GroupChannelUiState.Ready(group.name, NetworkMode.ISOLATED, group.key), height = 1300)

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
