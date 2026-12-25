package org.pawtrace.core.model

/**
 * The combinations of LoRa settings that the firmware offers, named as in Meshtastic. The nodes need the same
 * one to hear each other. The slow ones reach further, and the fast ones leave the air free sooner.
 */
public enum class RadioPreset {
    LONG_FAST,
    LONG_MODERATE,
    LONG_SLOW,
    LONG_TURBO,
    MEDIUM_FAST,
    MEDIUM_SLOW,
    SHORT_FAST,
    SHORT_SLOW,
    SHORT_TURBO,

    /** The next ones are only for some regions. */
    LITE_FAST,
    LITE_SLOW,
    NARROW_FAST,
    NARROW_SLOW,
}
