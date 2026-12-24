package org.pawtrace.core.mapui.style

import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource

/** Replaces the data of a source. A style that is being replaced does not accept data any more. */
internal fun Style.write(
    source: String,
    geoJson: String,
) {
    if (isFullyLoaded) getSourceAs<GeoJsonSource>(source)?.setGeoJson(geoJson)
}
