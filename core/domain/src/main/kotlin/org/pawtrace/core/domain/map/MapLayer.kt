package org.pawtrace.core.domain.map

import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.ToggleSetting

/** What the user can take off the map (RF-MAP-08). The animals are always there. */
public enum class MapLayer(
    public val setting: ToggleSetting,
) {
    BASE(Defaults.UI_MAP_BASE),
    RELIEF(Defaults.UI_MAP_RELIEF),
    TRACKS(Defaults.UI_MAP_TRACKS),
    ZONES(Defaults.UI_MAP_ZONES),
    MARKERS(Defaults.UI_MAP_MARKERS),

    /** Those that no animal wears. */
    NODES(Defaults.UI_MAP_NODES),
}
