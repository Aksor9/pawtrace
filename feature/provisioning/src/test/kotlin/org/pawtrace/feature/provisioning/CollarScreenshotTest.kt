package org.pawtrace.feature.provisioning

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.hardware.HardwareCapabilities
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.mesh.NodeSearch
import org.pawtrace.core.domain.provisioning.CollarCheck
import org.pawtrace.core.domain.provisioning.GroupChannel
import org.pawtrace.core.domain.provisioning.NodeSnapshot
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.provisioning.Readiness
import org.pawtrace.core.domain.provisioning.SetupPlan
import org.pawtrace.core.domain.provisioning.differencesWith
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.RadioPreset
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.provisioning.collar.CollarSetupLinks
import org.pawtrace.feature.provisioning.collar.CollarSetupScreen
import org.pawtrace.feature.provisioning.collar.CollarSetupUiState

class CollarScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val group = GroupChannel("Animals", Secret(ByteArray(32) { (it * 37).toByte() }))
    private val new = NodeConfiguration(role = NodeRole.CLIENT, administrators = emptySet())
    private val own =
        NodeConfiguration(
            region = "EU_868",
            name = NodeName("Luna", "Luna"),
            administrators = setOf(PublicKey("key")),
        )
    private val plan =
        SetupPlan.of(
            NodeTemplate.TRACKER,
            AppSettings.DEFAULT,
            NodeSnapshot(GatewayInfo(NodeNum(7), "2.7.0"), new, HardwareCapabilities.CONSERVATIVE, NodePin("482913")),
            group,
            own,
        )
    private val checking = CollarSetupUiState.Checking(NodeNum(7), "Luna", CollarCheck(), hasAnimals = true)

    private fun captureCollar(
        name: String,
        state: CollarSetupUiState,
        height: Int = 760,
    ) = capture("collar-$name") {
        CollarSetupScreen(state, {}, {}, CollarSetupLinks({}, {}, {}, {}, {}, {}), Modifier.height(height.dp))
    }

    @Test
    fun loading() = captureCollar("loading", CollarSetupUiState.Loading)

    @Test
    fun withoutGroup() = captureCollar("no-group", CollarSetupUiState.Blocked(Readiness.NoGroup))

    @Test
    fun error() = captureCollar("error", CollarSetupUiState.Blocked(Readiness.Unread(AppError.Timeout("node"))))

    @Test
    fun gatewayFirst() {
        val differences =
            NodeConfiguration(radioPreset = RadioPreset.LONG_SLOW).differencesWith(group, AppSettings.DEFAULT)
        captureCollar("gateway-first", CollarSetupUiState.Blocked(Readiness.GatewayFirst(differences)))
    }

    @Test
    fun empty() =
        captureCollar(
            "empty",
            CollarSetupUiState.Search(NodeSearch(found = emptyList()), AppError.WrongPin),
        )

    @Test
    fun search() {
        val collar = NearbyGateway(GatewayTarget.Ble("24:6F:28:AA:BB:CC"), "Meshtastic bbcc", rssi = -48)
        captureCollar("search", CollarSetupUiState.Search(NodeSearch(found = listOf(collar))))
    }

    @Test
    fun connecting() {
        val target = GatewayTarget.Ble("24:6F:28:AA:BB:CC")
        captureCollar("connecting", CollarSetupUiState.Connecting("Meshtastic bbcc", ConnectionState.Bonding(target)))
    }

    @Test
    fun review() =
        captureCollar(
            "review",
            CollarSetupUiState.Review("Luna", isNameValid = true, "SenseCAP T1000-E", plan),
            height = 1750,
        )

    @Test
    fun reset() {
        val copies = listOf(Samples.collarCopy(Samples.NODE, "Luna"), Samples.collarCopy(NodeNum(8), "Nala"))
        captureCollar(
            "reset",
            CollarSetupUiState.Review(
                "Luna",
                isNameValid = true,
                "SenseCAP T1000-E",
                plan.copy(changes = plan.changes.take(2)),
                copies,
                copies.first(),
                isLost = true,
            ),
            height = 1100,
        )
    }

    @Test
    fun complete() =
        captureCollar(
            "complete",
            checking.copy(
                check = CollarCheck(isHeard = true, obeys = true, position = Samples.fix(minute = 0), isOver = true),
            ),
        )

    @Test
    fun withoutPosition() =
        captureCollar(
            "no-position",
            checking.copy(check = CollarCheck(isHeard = true, obeys = true, isOver = true)),
            height = 900,
        )
}
