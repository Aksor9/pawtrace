package org.pawtrace.core.testing.contract

import org.pawtrace.core.domain.device.Notifier
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.ActivityRepository
import org.pawtrace.core.domain.repository.HistoryArchive
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.PhotoStore
import org.pawtrace.core.domain.repository.PositionRepository
import org.pawtrace.core.domain.repository.UserTrackRepository
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.GatewayTarget

// Some contracts need more than the port: what is behind it, or another port of the same storage.

/** A source together with the hardware behind it, which the test controls. */
public interface SensorBench<S, V> {
    public val source: S

    /** Whether the sensor is on. */
    public val isOn: Boolean

    /** Makes the sensor measure [value]. */
    public suspend fun deliver(value: V)
}

/** A notifier together with the screen of the phone. */
public interface NotifierBench {
    public val notifier: Notifier

    /** Alerts on screen, in any order. */
    public val shown: Collection<AlertEventId>

    public fun blockNotifications()
}

/** Both ports of one implementation: a position also updates its node. */
public class PositionStorage(
    public val positions: PositionRepository,
    public val nodes: NodeRepository,
)

/** Both ports of one implementation: a new outing takes the positions that it already has. */
public class OutingStorage(
    public val outings: OutingRepository,
    public val positions: PositionRepository,
)

/** Both ports of one implementation: a track belongs to an outing. */
public class UserTrackStorage(
    public val track: UserTrackRepository,
    public val outings: OutingRepository,
)

/** The activity of the outings, together with what it depends on. */
public class ActivityStorage(
    public val activities: ActivityRepository,
    public val outings: OutingRepository,
    public val archive: HistoryArchive,
)

/** The archive together with those that it takes the history from. */
public class HistoryStorage(
    public val archive: HistoryArchive,
    public val outings: OutingRepository,
    public val positions: PositionRepository,
    public val track: UserTrackRepository,
)

/** An implementation together with a gateway that it can reach. */
public class MeshGatewayBench(
    public val gateway: MeshGateway,
    public val target: GatewayTarget,
) {
    internal suspend fun connect() = gateway.connect(target, DefaultProtocolProfile.value)
}

/** Photos together with the files of the phone. */
public interface PhotoBench {
    public val photos: PhotoStore

    /** Address of something that can be opened as a picture. */
    public val picture: String

    /** Address of something that is not a picture. */
    public val text: String

    public fun exists(photo: String): Boolean
}
