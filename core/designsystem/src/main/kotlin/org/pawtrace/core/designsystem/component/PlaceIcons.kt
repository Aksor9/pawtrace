package org.pawtrace.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import org.pawtrace.core.designsystem.R

/** What a marker of the user can be (RF-MAP-11). The keys are stored, so never change one. */
object PlaceIcons {
    /** Any other thing. */
    private val PIN = PlaceIcon("pin", R.drawable.ic_marker_pin, R.string.marker_pin)

    /** What the user can choose, in the order of the form. */
    val all: List<PlaceIcon> =
        listOf(
            PlaceIcon("car", R.drawable.ic_marker_car, R.string.marker_car),
            PlaceIcon("meeting", R.drawable.ic_marker_flag, R.string.marker_meeting),
            PlaceIcon("shelter", R.drawable.ic_marker_hut, R.string.marker_shelter),
            PIN,
        )

    /** A pin for the key of a newer version of the app. */
    fun of(key: String): PlaceIcon = all.find { it.key == key } ?: PIN

    @Composable
    fun painter(key: String): Painter = painterResource(of(key).drawable)
}

class PlaceIcon internal constructor(
    val key: String,
    @param:DrawableRes internal val drawable: Int,
    /** What it is. It is also the name of the marker, if the user writes none. */
    @param:StringRes val label: Int,
)
