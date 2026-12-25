package org.pawtrace.core.domain.settings

/** Which animals the app shows. The user decides it the first time (UJ-01), and can change it later (RF-SIM-03). */
public enum class AnimalSource { UNDECIDED, COLLARS, SIMULATOR }

public enum class Units { METRIC, IMPERIAL }

public enum class CoordinateFormat { DECIMAL, DMS, UTM }

public enum class ThemeMode { SYSTEM, LIGHT, DARK, HIGH_CONTRAST, NIGHT }

public enum class AppLanguage { SYSTEM, ES, EN }

public enum class Hand { RIGHT, LEFT }

/** Sets of parameters for a kind of use (REV-17). [CUSTOM] means that the user chose their own. */
public enum class UsageProfile { HIKING, LIVESTOCK, RESCUE, HUNTING, CUSTOM }

/** What happens with search mode when a critical alert fires. */
public enum class AutoSearch { NEVER, ASK, ALWAYS }

/** When the GPS of the gateway replaces that of the phone. */
public enum class GatewayGpsUse { NEVER, AUTOMATIC, ALWAYS }

/** Where altitudes come from. [AUTOMATIC] prefers a downloaded elevation model. */
public enum class ElevationSource { GPS, ELEVATION_MODEL, AUTOMATIC }

public enum class WeekStart { MONDAY, SUNDAY }

/** Each thing that the app writes in a node. The first ones are not in the templates. */
public enum class NodeField {
    REGION,

    /** All the nodes of the group have these four in the same way. */
    RADIO_PRESET,
    FREQUENCY_SLOT,
    MAIN_CHANNEL,
    POSITION_IN_OTHER_CHANNELS,

    /** Each node has its own. */
    NAME,
    ADMINISTRATORS,
    BLUETOOTH,
    ROLE,
    POSITION_BROADCAST,
    GPS_UPDATE,
    SMART_BROADCAST,
    POSITION_FLAGS,
    DEVICE_TELEMETRY,
    EXTERNAL_NOTIFICATION_BELL,
}

/** Bluetooth of a node after provisioning it (REV-10). */
public enum class NodeBluetooth { RANDOM_PIN, DISABLED }

/** Whether the group shares the public mesh or stays apart from it (REV-13). */
public enum class NetworkMode { SHARED, ISOLATED }
