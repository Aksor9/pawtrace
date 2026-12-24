package org.pawtrace.core.mapui.style

/** One layer of a style, as in its JSON. MapLibre draws them in order, the first one at the bottom. */
internal typealias Layer = Map<String, Any>

/** An expression of MapLibre, which it computes for each thing on the map. */
internal typealias Expression = List<Any>

/** Writes the layers that draw one source of vector tiles. */
internal class SourceLayers(
    private val source: String,
) {
    /**
     * @param tiles the name that the source gives to these things.
     * @param filter which of them.
     */
    fun layer(
        id: String,
        type: String,
        tiles: String,
        filter: Expression? = null,
        minZoom: Int = 0,
        look: Look,
    ): Layer =
        buildMap {
            put("id", "$source-$id")
            put("type", type)
            put("source", source)
            put("source-layer", tiles)
            if (filter != null) put("filter", filter)
            if (minZoom > 0) put("minzoom", minZoom)
            put("layout", look.layout)
            put("paint", look.paint)
        }

    /** What MapLibre separates in two: how things are placed and how they are painted. */
    class Look(
        val paint: Map<String, Any>,
        val layout: Map<String, Any> = emptyMap(),
    ) {
        companion object {
            fun area(
                color: Any,
                opacity: Any = 1,
            ) = Look(mapOf("fill-color" to color, "fill-opacity" to opacity, "fill-antialias" to false))

            fun line(
                color: Any,
                width: Any,
                vararg paint: Pair<String, Any>,
                layout: Map<String, Any> = emptyMap(),
            ) = Look(mapOf("line-color" to color, "line-width" to width) + paint, layout)
        }
    }
}

internal fun get(property: String): Expression = listOf("get", property)

internal fun has(property: String): Expression = listOf("has", property)

internal fun not(condition: Expression): Expression = listOf("!", condition)

internal fun all(vararg conditions: Expression): Expression = listOf("all") + conditions

internal fun isOneOf(
    property: String,
    values: List<String>,
): Expression = listOf("in", get(property), listOf("literal", values))

internal fun isOneOf(
    property: String,
    vararg values: String,
): Expression = isOneOf(property, values.asList())

/** The first value that exists. */
internal fun firstOf(vararg values: Any): Expression = listOf("coalesce") + values

/** One value for each group of texts of a [property], and [other] for the rest. */
internal fun choose(
    property: String,
    values: List<Pair<List<String>, Any>>,
    other: Any,
): Expression = listOf("match", get(property)) + values.flatMap { (texts, value) -> listOf(texts, value) } + other

/** Values that change little by little between some zooms. */
internal fun byZoom(vararg stops: Pair<Number, Any>): Expression =
    listOf("interpolate", listOf("linear"), listOf("zoom")) + stops.flatMap { (zoom, value) -> listOf(zoom, value) }
