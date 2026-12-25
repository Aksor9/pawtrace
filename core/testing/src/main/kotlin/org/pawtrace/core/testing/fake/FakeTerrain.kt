package org.pawtrace.core.testing.fake

import org.pawtrace.core.domain.map.Terrain
import org.pawtrace.core.model.LatLonE7

/** Without relief maps, unless the test says how high each place is. */
public class FakeTerrain(
    public var heightM: (LatLonE7) -> Double? = { null },
) : Terrain {
    override suspend fun heightsM(places: List<LatLonE7>): List<Double?> = places.map(heightM)
}
