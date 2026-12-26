package org.pawtrace.feature.provisioning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.command.CommandPriority
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandRecordId
import org.pawtrace.core.domain.command.CommandReport
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.provisioning.Administrator
import org.pawtrace.core.domain.provisioning.CollarAccess
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.provisioning.access.Bluetooth
import org.pawtrace.feature.provisioning.access.CollarAccessScreen
import org.pawtrace.feature.provisioning.access.CollarAccessUiState
import kotlin.time.Duration.Companion.minutes

class CollarAccessScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val now = Samples.START + 20.minutes
    private val own = NodeContact(NodeNum(9), NodeName("My T-Beam", "Mine"), PublicKey("b3du"))
    private val alba = Samples.owned(Samples.NODE, Samples.START).owner
    private val mine = Administrator(own.publicKey, own.node, own.name.long, isMine = true)
    private val hers = Administrator(alba.publicKey, alba.node, alba.name.long)
    private val unknown = Administrator(PublicKey("c29tZWJvZHk="))
    private val access = CollarAccess("Nala", limit = 3, own = own)

    private fun captureAccess(
        name: String,
        state: CollarAccessUiState,
    ) = capture("access-$name") { CollarAccessScreen(state, {}, {}, {}, Modifier.height(1200.dp)) }

    private fun request(
        status: CommandStatus,
        error: AppError? = null,
    ): CommandReport {
        val id = CommandRecordId("1")
        val record =
            CommandRecord(id, Samples.NODE, CommandType.READ_ADMINISTRATORS, CommandPriority.USER, Samples.START)
        return CommandReport(record.moveTo(CommandStatus.SENT, now).moveTo(status, now, error?.code))
    }

    @Test
    fun loading() = captureAccess("loading", CollarAccessUiState.Loading)

    /** Nobody knows anything yet. */
    @Test
    fun empty() =
        captureAccess(
            "empty",
            CollarAccessUiState.Ready(access.copy(request = request(CommandStatus.ACKNOWLEDGED)), now),
        )

    @Test
    fun error() {
        val refused = access.copy(owner = alba, request = request(CommandStatus.FAILED, AppError.NotAuthorized))
        captureAccess("error", CollarAccessUiState.Ready(refused, now))
    }

    @Test
    fun content() {
        val shared =
            access.copy(
                administrators = listOf(mine.copy(isOwner = true), hers),
                saidAt = Samples.START,
                owner = own,
                candidates = listOf(Node(NodeNum(12), longName = "Luis", publicKey = PublicKey("bHVpcw=="))),
                request = request(CommandStatus.ANSWERED),
                bluetooth = BluetoothState.OWN_PIN,
            )
        captureAccess("content", CollarAccessUiState.Ready(shared, now))
    }

    @Test
    fun ofSomebodyElse() {
        val others =
            access.copy(
                administrators = listOf(hers.copy(isOwner = true), mine, unknown),
                saidAt = Samples.START,
                owner = alba,
            )
        captureAccess("other", CollarAccessUiState.Ready(others, now))
    }

    /** The rest of the screen is in the other pictures. */
    @Test
    fun bluetooth() {
        val mine = access.copy(administrators = listOf(mine), bluetoothSaidAt = Samples.START)
        capture("access-bluetooth") {
            Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
                listOf(BluetoothState.FACTORY_PIN, BluetoothState.OWN_PIN).forEach {
                    Bluetooth(CollarAccessUiState.Ready(mine.copy(bluetooth = it), now), {}, {})
                }
            }
        }
    }
}
