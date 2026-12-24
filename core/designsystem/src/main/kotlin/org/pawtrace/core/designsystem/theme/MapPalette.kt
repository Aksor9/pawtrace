package org.pawtrace.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * The colours of a base map in one theme. Those of the ground are pale, so that the animals and their tracks
 * stand out.
 */
@Immutable
data class MapPalette(
    val ground: Ground,
    val lines: Lines,
    val labels: Labels,
    val relief: Relief,
    /** From 0 to 1, for the maps that are images, which bring their own colours. */
    val imageBrightness: Float = 1f,
) {
    @Immutable
    data class Ground(
        val land: Color,
        val forest: Color,
        val scrub: Color,
        val grass: Color,
        val rock: Color,
        val ice: Color,
        val wetland: Color,
        val town: Color,
        val water: Color,
    )

    @Immutable
    data class Lines(
        val stream: Color,
        val road: Color,
        val mainRoad: Color,
        /** Around the roads, and also the railways and the buildings. */
        val edge: Color,
        val track: Color,
        val path: Color,
        val cliff: Color,
        val border: Color,
        /** Around protected areas, where other rules can apply to dogs. */
        val park: Color,
    )

    /** Over a [halo], which is what makes them readable over anything. */
    @Immutable
    data class Labels(
        val ink: Color,
        val muted: Color,
        val water: Color,
        val halo: Color,
    )

    /** The light comes from the north-west. */
    @Immutable
    data class Relief(
        val shade: Color,
        val light: Color,
        val strength: Float,
    )
}
