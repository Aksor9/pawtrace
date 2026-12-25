package org.pawtrace.core.domain.mesh

import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.PublicKey

/**
 * What a collar only does for its administrators (SDD §9.5). What it says arrives as an event, before the
 * command is answered.
 */
public sealed interface CollarOrder {
    /** How often it works. It says it with [MeshEvent.IntervalsReported]. */
    public data object ReadIntervals : CollarOrder

    /**
     * To work with these [intervals], and nothing else of it changes. If it already does, nothing is sent. It says
     * the ones that it has with [MeshEvent.IntervalsReported].
     *
     * @property canReplace whether to change a collar that now works with these other ones.
     */
    public class ChangeIntervals(
        public val intervals: TrackerIntervals,
        public val canReplace: (TrackerIntervals) -> Boolean = { true },
    ) : CollarOrder

    /** Who can change it. It says it with [MeshEvent.AdministratorsReported]. */
    public data object ReadAdministrators : CollarOrder

    /**
     * To obey others too, or not any more. It says who they are with [MeshEvent.AdministratorsReported].
     *
     * @property change who they are after it, from who they are now. If they are the same, nothing is sent.
     */
    public class ChangeAdministrators(
        public val change: (Set<PublicKey>) -> AppResult<Set<PublicKey>>,
    ) : CollarOrder

    /** Who can connect to it by Bluetooth. It says it with [MeshEvent.BluetoothReported]. */
    public data object ReadBluetooth : CollarOrder

    /**
     * To let others connect by Bluetooth, or not any more. It says how it is with [MeshEvent.BluetoothReported].
     *
     * @property change how it is after it, from how it is now. If it is the same, nothing is sent.
     */
    public class ChangeBluetooth(
        public val change: (BluetoothAccess) -> BluetoothAccess,
    ) : CollarOrder
}
