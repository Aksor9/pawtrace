package org.pawtrace.core.mapui.style

import androidx.annotation.DrawableRes
import org.pawtrace.core.mapui.R

/**
 * What the map marks with a picture: what helps to find the way, or to guess where an animal went.
 *
 * @property kinds as the source calls them.
 * @property drawable `null` for a triangle, as in any map of the mountains.
 */
internal enum class PlaceIcon(
    @param:DrawableRes val drawable: Int?,
    vararg kinds: String,
) {
    PEAK(null, "peak", "hill", "volcano"),
    SPRING(R.drawable.ic_place_spring, "spring", "drinking_water"),
    HUT(R.drawable.ic_place_hut, "alpine_hut", "wilderness_hut", "shelter"),
    CAMP(R.drawable.ic_place_camp, "camp_site"),
    CAVE(R.drawable.ic_place_cave, "cave_entrance"),
    VIEWPOINT(R.drawable.ic_place_viewpoint, "viewpoint"),
    PARKING(R.drawable.ic_place_parking, "parking"),
    CHURCH(R.drawable.ic_place_church, "place_of_worship", "wayside_shrine"),
    RUINS(R.drawable.ic_place_ruins, "ruins", "castle", "fort"),
    HOSPITAL(R.drawable.ic_place_hospital, "hospital", "clinic", "doctors", "veterinary"),
    ;

    val kinds: List<String> = kinds.asList()

    /** Name of the picture in the style. */
    val id: String = "place/$name"
}
