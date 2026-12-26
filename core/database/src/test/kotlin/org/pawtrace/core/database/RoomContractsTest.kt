package org.pawtrace.core.database

import kotlinx.coroutines.test.TestScope
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.testing.contract.ActivityRepositoryContract
import org.pawtrace.core.testing.contract.ActivityStorage
import org.pawtrace.core.testing.contract.AlertRepositoryContract
import org.pawtrace.core.testing.contract.CollarCopyRepositoryContract
import org.pawtrace.core.testing.contract.CommandRepositoryContract
import org.pawtrace.core.testing.contract.ContractCase
import org.pawtrace.core.testing.contract.GatewayRepositoryContract
import org.pawtrace.core.testing.contract.HistoryArchiveContract
import org.pawtrace.core.testing.contract.HistoryStorage
import org.pawtrace.core.testing.contract.IntervalRepositoryContract
import org.pawtrace.core.testing.contract.MapRegionStoreContract
import org.pawtrace.core.testing.contract.NodeRepositoryContract
import org.pawtrace.core.testing.contract.OutingRepositoryContract
import org.pawtrace.core.testing.contract.OutingStorage
import org.pawtrace.core.testing.contract.PacketLogContract
import org.pawtrace.core.testing.contract.PlaceRepositoryContract
import org.pawtrace.core.testing.contract.PortContract
import org.pawtrace.core.testing.contract.PositionRepositoryContract
import org.pawtrace.core.testing.contract.PositionStorage
import org.pawtrace.core.testing.contract.SubjectRepositoryContract
import org.pawtrace.core.testing.contract.TelemetryRepositoryContract
import org.pawtrace.core.testing.contract.UserTrackRepositoryContract
import org.pawtrace.core.testing.contract.UserTrackStorage
import org.robolectric.ParameterizedRobolectricTestRunner

/** The repositories meet the same contracts as the fakes that the rest of the tests use. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class RoomContractsTest(
    @Suppress("unused") private val name: String,
    private val case: (suspend TestScope.() -> PawTraceStorage) -> ContractCase,
) {
    private val database = inMemoryDatabase()

    @After
    fun close() = database.close()

    @Test
    fun meetsTheContract() = case { database.storage() }.run()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> =
            of("subjects", SubjectRepositoryContract) { it.subjects } +
                of("nodes", NodeRepositoryContract) { it.withSubjects().nodes } +
                of("copies of the collars", CollarCopyRepositoryContract) { it.collarCopies } +
                of("positions", PositionRepositoryContract) {
                    it.withSubjects().run { PositionStorage(positions, nodes) }
                } +
                of("telemetry", TelemetryRepositoryContract) { it.telemetry } +
                of("outings", OutingRepositoryContract) {
                    it.withSubjects().run { OutingStorage(outings, positions) }
                } +
                of("history", HistoryArchiveContract) {
                    it.withNala().run { HistoryStorage(history, outings, positions, userTracks) }
                } +
                of("user track", UserTrackRepositoryContract) { UserTrackStorage(it.userTracks, it.outings) } +
                of("activities", ActivityRepositoryContract) {
                    it.withNala().run { ActivityStorage(activities, outings, history) }
                } +
                of("alerts", AlertRepositoryContract) { it.withSubjects().alerts } +
                of("regions", MapRegionStoreContract) { it.regions } +
                of("gateways", GatewayRepositoryContract) { it.gateways } +
                of("places", PlaceRepositoryContract) { it.places } +
                of("commands", CommandRepositoryContract) { it.withNode().commands } +
                of("intervals", IntervalRepositoryContract) { it.withNode().intervals } +
                of("packets", PacketLogContract) { it.packets }

        /** One test per case. The storage is created later, inside Robolectric. */
        private fun <P : Any> of(
            name: String,
            contract: PortContract<P>,
            port: suspend (PawTraceStorage) -> P,
        ): List<Array<Any>> =
            contract.cases { error("Only for the names") }.mapIndexed { index, case ->
                val create = { storage: suspend TestScope.() -> PawTraceStorage ->
                    contract.cases { port(storage()) }[index]
                }
                arrayOf("$name: ${case.name}", create)
            }
    }
}
