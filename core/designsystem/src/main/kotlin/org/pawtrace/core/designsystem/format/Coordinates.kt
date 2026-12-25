package org.pawtrace.core.designsystem.format

import org.pawtrace.core.domain.settings.CoordinateFormat
import org.pawtrace.core.geo.CoordinateFormatter
import org.pawtrace.core.model.LatLonE7

/** A place as the user wants to read it (RF-MAP-09). There is no UTM near the poles. */
fun LatLonE7.text(format: CoordinateFormat): String =
    when (format) {
        CoordinateFormat.DECIMAL -> CoordinateFormatter.decimal(this)
        CoordinateFormat.DMS -> CoordinateFormatter.dms(this)
        CoordinateFormat.UTM -> CoordinateFormatter.utm(this) ?: CoordinateFormatter.decimal(this)
    }
