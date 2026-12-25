package org.pawtrace.core.testing

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.device.HeadingSource
import org.pawtrace.core.domain.device.LocationSource
import org.pawtrace.core.domain.hardware.HardwareCapabilities
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.DownloadStrategy
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Heading
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.MapSourcePolicy
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.testing.contract.ActivityRepositoryContract
import org.pawtrace.core.testing.contract.ActivityStorage
import org.pawtrace.core.testing.contract.AlertRepositoryContract
import org.pawtrace.core.testing.contract.CollarCopyRepositoryContract
import org.pawtrace.core.testing.contract.CommandRepositoryContract
import org.pawtrace.core.testing.contract.ContractCase
import org.pawtrace.core.testing.contract.GatewayRepositoryContract
import org.pawtrace.core.testing.contract.HardwareRegistryContract
import org.pawtrace.core.testing.contract.HeadingSourceContract
import org.pawtrace.core.testing.contract.HistoryArchiveContract
import org.pawtrace.core.testing.contract.HistoryStorage
import org.pawtrace.core.testing.contract.IntervalRepositoryContract
import org.pawtrace.core.testing.contract.LocationSourceContract
import org.pawtrace.core.testing.contract.MapRegionStoreContract
import org.pawtrace.core.testing.contract.MapSourceRegistryContract
import org.pawtrace.core.testing.contract.MeshGatewayBench
import org.pawtrace.core.testing.contract.MeshGatewayContract
import org.pawtrace.core.testing.contract.NodeRepositoryContract
import org.pawtrace.core.testing.contract.NotifierBench
import org.pawtrace.core.testing.contract.NotifierContract
import org.pawtrace.core.testing.contract.OutingRepositoryContract
import org.pawtrace.core.testing.contract.OutingStorage
import org.pawtrace.core.testing.contract.PacketLogContract
import org.pawtrace.core.testing.contract.PhotoBench
import org.pawtrace.core.testing.contract.PhotoStoreContract
import org.pawtrace.core.testing.contract.PlaceRepositoryContract
import org.pawtrace.core.testing.contract.PositionRepositoryContract
import org.pawtrace.core.testing.contract.PositionStorage
import org.pawtrace.core.testing.contract.SecretStoreContract
import org.pawtrace.core.testing.contract.SensorBench
import org.pawtrace.core.testing.contract.SettingsRepositoryContract
import org.pawtrace.core.testing.contract.SubjectRepositoryContract
import org.pawtrace.core.testing.contract.TelemetryRepositoryContract
import org.pawtrace.core.testing.contract.UserTrackRepositoryContract
import org.pawtrace.core.testing.contract.UserTrackStorage
import org.pawtrace.core.testing.fake.FakeHeadingSource
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.FakeNotifier
import org.pawtrace.core.testing.fake.InMemoryActivityRepository
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryCollarCopyRepository
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryGatewayRepository
import org.pawtrace.core.testing.fake.InMemoryHardwareRegistry
import org.pawtrace.core.testing.fake.InMemoryHistoryArchive
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.pawtrace.core.testing.fake.InMemoryMapSourceRegistry
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPacketLog
import org.pawtrace.core.testing.fake.InMemoryPhotoStore
import org.pawtrace.core.testing.fake.InMemoryPlaceRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.InMemoryTelemetryRepository
import org.pawtrace.core.testing.fake.InMemoryUserTrackRepository
import kotlin.test.Test
import kotlin.test.assertEquals

/** The fakes meet the same contracts as the adapters, so that a test with a fake proves something. */
class FakeContractsTest {
    private fun List<ContractCase>.asTests(): List<DynamicTest> = map { dynamicTest(it.name) { it.run() } }

    @TestFactory
    fun subjects() = SubjectRepositoryContract.cases { InMemorySubjectRepository() }.asTests()

    @TestFactory
    fun photos() =
        PhotoStoreContract
            .cases {
                object : PhotoBench {
                    override val picture = "content://gallery/1"
                    override val text = "content://documents/1"
                    override val photos = InMemoryPhotoStore(picture)

                    override fun exists(photo: String) = photo in photos.photos
                }
            }.asTests()

    @TestFactory
    fun nodes() = NodeRepositoryContract.cases { InMemoryNodeRepository() }.asTests()

    @TestFactory
    fun collarCopies() = CollarCopyRepositoryContract.cases { InMemoryCollarCopyRepository() }.asTests()

    @TestFactory
    fun positions() =
        PositionRepositoryContract
            .cases {
                val nodes = InMemoryNodeRepository()
                PositionStorage(InMemoryPositionRepository(nodes), nodes)
            }.asTests()

    @TestFactory
    fun telemetry() = TelemetryRepositoryContract.cases { InMemoryTelemetryRepository() }.asTests()

    @TestFactory
    fun packets() = PacketLogContract.cases { InMemoryPacketLog() }.asTests()

    @TestFactory
    fun outings() =
        OutingRepositoryContract
            .cases {
                val positions = InMemoryPositionRepository()
                OutingStorage(InMemoryOutingRepository(positions), positions)
            }.asTests()

    @TestFactory
    fun activities() =
        ActivityRepositoryContract
            .cases {
                val outings = InMemoryOutingRepository()
                ActivityStorage(InMemoryActivityRepository(outings), outings, InMemoryHistoryArchive(outings))
            }.asTests()

    @TestFactory
    fun userTrack() =
        UserTrackRepositoryContract
            .cases {
                val outings = InMemoryOutingRepository()
                UserTrackStorage(InMemoryUserTrackRepository(outings), outings)
            }.asTests()

    @TestFactory
    fun history() =
        HistoryArchiveContract
            .cases {
                val positions = InMemoryPositionRepository()
                val outings = InMemoryOutingRepository(positions)
                val track = InMemoryUserTrackRepository(outings)
                val archive = InMemoryHistoryArchive(outings, positions, track) { it.value == "nala" }
                HistoryStorage(archive, outings, positions, track)
            }.asTests()

    @TestFactory
    fun alerts() = AlertRepositoryContract.cases { InMemoryAlertRepository() }.asTests()

    @TestFactory
    fun commands() = CommandRepositoryContract.cases { InMemoryCommandRepository() }.asTests()

    @TestFactory
    fun intervals() = IntervalRepositoryContract.cases { InMemoryIntervalRepository() }.asTests()

    @TestFactory
    fun places() = PlaceRepositoryContract.cases { InMemoryPlaceRepository() }.asTests()

    @TestFactory
    fun settings() = SettingsRepositoryContract.cases { InMemorySettingsRepository() }.asTests()

    @TestFactory
    fun secrets() = SecretStoreContract.cases { InMemorySecretStore() }.asTests()

    @TestFactory
    fun locations() =
        LocationSourceContract
            .cases {
                object : SensorBench<LocationSource, UserLocation> {
                    override val source = FakeLocationSource()
                    override val isOn get() = source.isOn

                    override suspend fun deliver(value: UserLocation) = source.deliver(value)
                }
            }.asTests()

    @TestFactory
    fun headings() =
        HeadingSourceContract
            .cases {
                object : SensorBench<HeadingSource, Heading> {
                    override val source = FakeHeadingSource()
                    override val isOn get() = source.isOn

                    override suspend fun deliver(value: Heading) = source.deliver(value)
                }
            }.asTests()

    @TestFactory
    fun notifications() =
        NotifierContract
            .cases {
                object : NotifierBench {
                    override val notifier = FakeNotifier()
                    override val shown: List<AlertEventId> get() = notifier.shown.map { it.event.id }

                    override fun blockNotifications() {
                        notifier.allowed = false
                    }
                }
            }.asTests()

    @TestFactory
    fun regions() = MapRegionStoreContract.cases { InMemoryMapRegionStore() }.asTests()

    @TestFactory
    fun sources() = MapSourceRegistryContract.cases { InMemoryMapSourceRegistry(listOf(basemap)) }.asTests()

    @TestFactory
    fun gateways() = GatewayRepositoryContract.cases { InMemoryGatewayRepository() }.asTests()

    @TestFactory
    fun hardware() =
        HardwareRegistryContract
            .cases { InMemoryHardwareRegistry(HardwareCapabilities.CONSERVATIVE.copy(hwModel = "TRACKER_T1000_E")) }
            .asTests()

    @TestFactory
    fun gateway() =
        MeshGatewayContract
            .cases { MeshGatewayBench(FakeMeshGateway(), GatewayTarget.Simulated("contract")) }
            .asTests()

    @Test
    fun `the fake gateway fails when told to`() =
        runTest {
            val gateway = FakeMeshGateway(connectResult = AppResult.Err(AppError.Timeout("handshake")))
            val result = gateway.connect(GatewayTarget.Simulated("x"), DefaultProtocolProfile.value)
            assertEquals(AppResult.Err(AppError.Timeout("handshake")), result)
            assertEquals(ConnectionState.Idle, gateway.connectionState.value)
            gateway.connectResult = AppResult.Ok(GatewayInfo(NodeNum(9), "2.7.27"))
            gateway.connect(GatewayTarget.Simulated("x"), DefaultProtocolProfile.value)
            gateway.sendText(NodeNum(2), "\u0007")
            assertEquals(listOf(NodeNum(2) to "\u0007"), gateway.texts.toList())
        }

    @Test
    fun `a failed refresh keeps the catalogue`() =
        runTest {
            val registry =
                InMemoryMapSourceRegistry(listOf(basemap), remote = AppResult.Err(AppError.Timeout("catalogue")))
            assertEquals(AppResult.Err(AppError.Timeout("catalogue")), registry.refresh())
            assertEquals(listOf(basemap), registry.sources.first())
        }

    private val basemap =
        MapSource(
            id = MapSourceId("basemap"),
            names = mapOf("en" to "Basemap"),
            kind = MapSourceKind.VECTOR,
            strategy = DownloadStrategy.PMTILES_EXTRACT,
            urls = listOf("https://example.org/map.pmtiles"),
            attribution = "OpenStreetMap contributors",
            license = "ODbL-1.0",
            policy = MapSourcePolicy(true, 15, 2_000_000_000, requiresApiKey = false, termsUrl = "https://example.org"),
        )
}
