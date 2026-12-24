package org.pawtrace.core.model

/**
 * Roles that the app can give to a node, named as in Meshtastic. The deprecated ones are missing, and
 * so is `LOST_AND_FOUND`: the community lost mode is out of scope (SDD §20.8).
 */
public enum class NodeRole {
    CLIENT,
    CLIENT_MUTE,
    CLIENT_HIDDEN,
    CLIENT_BASE,
    TRACKER,
    SENSOR,
    TAK,
    TAK_TRACKER,
    ROUTER,
    ROUTER_LATE,
}
