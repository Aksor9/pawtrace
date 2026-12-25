package org.pawtrace.core.domain.mesh

/**
 * In which part of its band a node talks. In some regions, such as `EU_868`, there is only one for the usual
 * presets, and then all of these are the same.
 */
public enum class FrequencySlot {
    /** That of the nodes that have just come from the shop, which is where everybody is. */
    PUBLIC_MESH,

    /** The name of the main channel decides it, so another name is almost always another frequency. */
    BY_CHANNEL_NAME,

    /** Somebody chose another one. The app does not write it. */
    OTHER,
}
