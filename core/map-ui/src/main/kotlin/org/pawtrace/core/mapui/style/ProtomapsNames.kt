package org.pawtrace.core.mapui.style

import org.pawtrace.core.designsystem.theme.MapPalette

/** The names and the places of [ProtomapsStyle]. */
internal class ProtomapsNames(
    private val palette: MapPalette.Labels,
    private val labels: MapLabels,
) {
    fun layers(tiles: SourceLayers): List<Layer> = with(tiles) { alongLines() + places() }

    private fun SourceLayers.alongLines() =
        listOf(
            layer(
                "path-names",
                "symbol",
                "roads",
                isOneOf("kind", "minor_road", "path"),
                minZoom = 14,
                look = labels.along(labels.name(), 11, palette.muted),
            ),
            layer(
                "road-names",
                "symbol",
                "roads",
                isOneOf("kind", "highway", "major_road"),
                minZoom = 10,
                look = labels.along(firstOf(get("ref"), labels.name()), 11, palette.ink),
            ),
            layer(
                "stream-names",
                "symbol",
                "water",
                isOneOf("kind", "river", "stream", "canal"),
                minZoom = 12,
                look = labels.along(labels.name(), 12, palette.water),
            ),
        )

    /** From the least important to the most, because the last ones are the first to take the room. */
    private fun SourceLayers.places(): List<Layer> {
        val isTime = listOf(">=", listOf("+", listOf("zoom"), 1), firstOf(get("min_zoom"), 0))
        val isSmall = isOneOf("kind_detail", "locality", "isolated_dwelling")
        val isQuarter = isOneOf("kind", "neighbourhood")
        val water = listOf("water", "lake", "basin", "reservoir", "glacier", "sea", "bay", "ocean", "wetland")
        return listOf(
            layer(
                "spots",
                "symbol",
                "places",
                listOf("any", all(isOneOf("kind", "locality"), isSmall), isQuarter),
                minZoom = 13,
                look = labels.point(labels.name(), 12, palette.muted),
            ),
            layer(
                "water-areas",
                "symbol",
                "water",
                all(IS_POINT, isTime),
                look = labels.point(labels.name(), 12, palette.water),
            ),
            layer(
                "water-places",
                "symbol",
                "pois",
                all(isOneOf("kind", water), isTime),
                minZoom = 10,
                look = labels.point(labels.name(), 12, palette.water),
            ),
            layer(
                "places",
                "symbol",
                "pois",
                all(isOneOf("kind", PlaceIcon.entries.flatMap { it.kinds }), isTime),
                minZoom = 10,
                look = labels.place(),
            ),
            layer(
                "towns",
                "symbol",
                "places",
                all(isOneOf("kind", "locality"), not(isSmall), isTime),
                look = labels.town(),
            ),
            layer(
                "countries",
                "symbol",
                "places",
                all(isOneOf("kind", "country", "region"), listOf("<", listOf("zoom"), 7)),
                look = labels.point(labels.name(), 13, palette.muted),
            ),
        )
    }
}
