package org.pawtrace.core.designsystem.format

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.geo.CoordinateFormatter
import org.pawtrace.core.model.PositionFix

/**
 * Where an animal was, for someone who can not see the app (RF-GUI-05). It says when with the whole date, because
 * nobody knows when the message will be read.
 */
fun Context.positionText(
    name: String,
    fix: PositionFix,
): String {
    val style = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR
    val time = DateUtils.formatDateTime(this, fix.fixTime.toEpochMilliseconds(), style)
    val decimal = CoordinateFormatter.decimal(fix.position)
    val place = decimal.replace(" ", "")
    return listOfNotNull(
        getString(R.string.share_seen, name, time),
        getString(R.string.alert_approximate).takeIf { fix.timeApproximate },
        decimal,
        CoordinateFormatter.utm(fix.position)?.let { getString(R.string.share_utm, it) },
        // The place twice, because without the second one some maps do not put a marker.
        "geo:$place?q=$place(${Uri.encode(name)})",
    ).joinToString("\n")
}

/** The user chooses the app that sends it. Without any that can, nothing happens. */
fun Context.sharePosition(
    name: String,
    fix: PositionFix,
) {
    val message = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, positionText(name, fix))
    startActivity(Intent.createChooser(message, null))
}
