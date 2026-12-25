package org.pawtrace.core.domain.map

import org.pawtrace.core.model.LatLonE7

/** How high the ground is, as the relief maps on the phone say. */
public interface Terrain {
    /** In metres over the sea, one for each of [places] in their order. `null` where no map on the phone knows it. */
    public suspend fun heightsM(places: List<LatLonE7>): List<Double?>
}
