package org.pawtrace.core.common

/**
 * An expected failure, as a value.
 *
 * [code] is stable: it appears in logs, diagnostics and issues, so never rename or reuse one.
 * Each area adds its own errors here, in the task that first needs them.
 */
public sealed class AppError(
    public val code: String,
    public val suggestedAction: SuggestedAction,
) {
    /** Key of the localized message; the UI maps it to a string resource. */
    public val messageKey: String
        get() = "error_" + code.lowercase().replace('-', '_')

    /** There is no connection with a gateway. */
    public data object NotConnected : AppError("CON-001", SuggestedAction.CONNECT_GATEWAY)

    /** The gateway does not answer: out of range, turned off or connected to another app. The app keeps trying. */
    public data object GatewayUnreachable : AppError("CON-002", SuggestedAction.RETRY)

    public data object BluetoothOff : AppError("CON-003", SuggestedAction.TURN_ON_BLUETOOTH)

    /** The user does not allow the app to use Bluetooth. */
    public data object BluetoothNotAllowed : AppError("CON-004", SuggestedAction.ALLOW_BLUETOOTH)

    public data object WrongPin : AppError("CON-005", SuggestedAction.RETRY)

    /** The phone remembers a pairing that the gateway has forgotten. */
    public data object PairingOutdated : AppError("CON-006", SuggestedAction.OPEN_BLUETOOTH_SETTINGS)

    public data object NotAGateway : AppError("CON-007", SuggestedAction.DISMISS)

    public data object FirmwareTooOld : AppError("CON-008", SuggestedAction.DISMISS)

    /** Without a region, a node does not transmit. */
    public data object RegionNotSet : AppError("CON-009", SuggestedAction.DISMISS)

    /** The user does not allow the app to reach devices in the same Wi-Fi network. Since Android 17. */
    public data object LocalNetworkNotAllowed : AppError("CON-010", SuggestedAction.ALLOW_LOCAL_NETWORK)

    /** The phone could not look for gateways. [reason] is the code of Android. */
    public data class SearchFailed(
        public val reason: Int,
    ) : AppError("CON-011", SuggestedAction.RETRY)

    /** Before Android 12, listening by Bluetooth needs the permission of the location. */
    public data object LocationNotAllowed : AppError("CON-012", SuggestedAction.ALLOW_LOCATION)

    /** Before Android 12, nothing is heard by Bluetooth with the location of the phone turned off. */
    public data object LocationOff : AppError("CON-013", SuggestedAction.TURN_ON_LOCATION)

    /** The node has no channel, so it can not decrypt anything. */
    public data object NoChannel : AppError("CON-014", SuggestedAction.DISMISS)

    /** The node does not accept orders from this gateway. */
    public data object NotAuthorized : AppError("CMD-001", SuggestedAction.DISMISS)

    /** The mesh or the node refused a command. [reason] is the name that the protocol gives it. */
    public data class Refused(
        public val reason: String,
    ) : AppError("CMD-002", SuggestedAction.RETRY)

    /** The collar has answered, but its GPS does not know where it is. */
    public data object NoPosition : AppError("CMD-003", SuggestedAction.RETRY)

    /** The collar answered a moment ago, and until a while later it ignores who asks again (REV-12). */
    public data object CollarResting : AppError("CMD-004", SuggestedAction.DISMISS)

    /** In a channel that everyone can read, the firmware does not let a collar speak so often (SDD §9.8). */
    public data object PublicChannel : AppError("CMD-005", SuggestedAction.DISMISS)

    /** A collar only obeys a few gateways, and it already has all of them. */
    public data object AdministratorsFull : AppError("CMD-006", SuggestedAction.DISMISS)

    /** An operation did not finish in its configured time. */
    public data class Timeout(
        public val operation: String,
    ) : AppError("GEN-001", SuggestedAction.RETRY)

    /** A value is outside what the app accepts. */
    public data class InvalidInput(
        public val field: String,
    ) : AppError("GEN-002", SuggestedAction.FIX_INPUT)

    /** Something that the operation needs does not exist, usually because it was just deleted. */
    public data class NotFound(
        public val what: String,
    ) : AppError("GEN-003", SuggestedAction.DISMISS)

    /** It can not be deleted because something else needs it. */
    public data class InUse(
        public val what: String,
    ) : AppError("GEN-004", SuggestedAction.DISMISS)

    /** That file is not a picture, or the phone can not open it. */
    public data object PictureUnreadable : AppError("ANI-001", SuggestedAction.DISMISS)

    /** Only one outing can be active at a time (REV-09). */
    public data object OutingInProgress : AppError("SAL-001", SuggestedAction.OPEN_OUTING)

    /** It is not a map file, or it is incomplete or broken. */
    public data object MapFileDamaged : AppError("MAP-001", SuggestedAction.DISMISS)

    /** A map file of a kind that the app can not read. */
    public data object MapFileUnsupported : AppError("MAP-002", SuggestedAction.DISMISS)

    /** The server only gives whole files, so it is not possible to take an area from one. */
    public data object MapRangesNotAllowed : AppError("MAP-003", SuggestedAction.DISMISS)

    /** The network or the server failed. The download continues later where it was. */
    public data object MapDownloadInterrupted : AppError("MAP-004", SuggestedAction.RETRY)

    /** The server does not have the map. */
    public data object MapNotAvailable : AppError("MAP-005", SuggestedAction.DISMISS)

    /** The map has nothing in that area with that detail. */
    public data object MapAreaEmpty : AppError("MAP-006", SuggestedAction.DISMISS)

    /** The area has more data than the source or the settings allow. */
    public data object MapAreaTooBig : AppError("MAP-007", SuggestedAction.DISMISS)

    /** The provider does not allow the download, or not with that key. */
    public data object MapAccessDenied : AppError("MAP-008", SuggestedAction.DISMISS)

    /** The new list of map sources is not valid, so the previous one stays. */
    public data object MapCatalogueInvalid : AppError("MAP-009", SuggestedAction.DISMISS)

    /** The phone would be left without the free space that the settings keep. */
    public data object MapNoSpace : AppError("MAP-010", SuggestedAction.DISMISS)

    /** All maps together would take more than the settings allow. */
    public data object MapStorageFull : AppError("MAP-011", SuggestedAction.DISMISS)

    /** The user does not allow notifications. */
    public data object NotificationsBlocked : AppError("NOT-001", SuggestedAction.ALLOW_NOTIFICATIONS)

    /** It is not GeoJSON, it has no areas, or one of them is wrong. */
    public data object ZoneFileUnreadable : AppError("ZON-001", SuggestedAction.DISMISS)

    /** It is not a document of this app, or part of it is missing. */
    public data object DocumentUnreadable : AppError("EXP-001", SuggestedAction.DISMISS)

    /** A later version of the app made it. */
    public data object DocumentTooNew : AppError("EXP-002", SuggestedAction.DISMISS)

    public data object PasswordNeeded : AppError("EXP-003", SuggestedAction.FIX_INPUT)

    /** Or somebody has changed the document. */
    public data object WrongPassword : AppError("EXP-004", SuggestedAction.FIX_INPUT)

    /** A link of Meshtastic with a radio that the app does not know how to copy. */
    public data object ChannelLinkUnsupported : AppError("EXP-005", SuggestedAction.DISMISS)

    /** The user does not let the app use the camera. */
    public data object CameraNotAllowed : AppError("EXP-006", SuggestedAction.ALLOW_CAMERA)

    /** The phone has none, or another app keeps it. */
    public data object CameraUnavailable : AppError("EXP-007", SuggestedAction.RETRY)

    /** A file that is much bigger than those of its kind. */
    public data object FileTooBig : AppError("STO-002", SuggestedAction.DISMISS)

    /** Local data could not be read or written. */
    public data class Storage(
        public val operation: String,
    ) : AppError("STO-001", SuggestedAction.RETRY)

    /** Anything not anticipated. [type] is the exception class only: messages may contain secrets. */
    public data class Unexpected(
        public val type: String,
    ) : AppError("GEN-999", SuggestedAction.REPORT)
}

/** What the UI offers the user next to the message. */
public enum class SuggestedAction {
    RETRY,
    CONNECT_GATEWAY,
    TURN_ON_BLUETOOTH,
    ALLOW_BLUETOOTH,
    OPEN_BLUETOOTH_SETTINGS,
    ALLOW_LOCAL_NETWORK,
    ALLOW_LOCATION,
    TURN_ON_LOCATION,
    FIX_INPUT,
    OPEN_OUTING,
    ALLOW_NOTIFICATIONS,
    ALLOW_CAMERA,
    DISMISS,
    REPORT,
}
