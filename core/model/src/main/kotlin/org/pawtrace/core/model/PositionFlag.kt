package org.pawtrace.core.model

/**
 * Optional fields that a tracker adds to its position packets, named as in Meshtastic's
 * `PositionFlags`. A tracker sends none of them unless it is configured to (REV-02).
 */
public enum class PositionFlag {
    ALTITUDE,
    ALTITUDE_MSL,
    GEOIDAL_SEPARATION,
    DOP,
    HVDOP,
    SATINVIEW,
    SEQ_NO,
    TIMESTAMP,
    HEADING,
    SPEED,
}
