package org.pawtrace.core.domain.map

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.pawtrace.core.model.DatedAddress
import org.pawtrace.core.model.DownloadStrategy
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.MapSourcePolicy
import org.pawtrace.core.model.TileFormat
import org.pawtrace.core.model.TileServer

/** A list of map sources, as it is in its JSON file (SDD §12.3). */
public data class MapCatalogue(
    /** Grows with each change, so that an old copy never replaces a newer one. */
    public val revision: Int,
    public val sources: List<MapSource>,
) {
    public operator fun contains(id: MapSourceId): Boolean = sources.any { it.id == id }

    public fun toJson(): String =
        json.encodeToString(CatalogueJson(SCHEMA_VERSION, revision, sources.map(SourceJson::of)))

    public companion object {
        /** Grows when an older app could not understand the file. New optional fields do not need it. */
        private const val SCHEMA_VERSION = 1
        private val json = Json { ignoreUnknownKeys = true }

        /** `null` if the text is not a valid catalogue: one wrong source makes all of it suspicious. */
        public fun parse(text: String): MapCatalogue? =
            try {
                json
                    .decodeFromString<CatalogueJson>(text)
                    .takeIf { it.schemaVersion == SCHEMA_VERSION }
                    ?.let { MapCatalogue(it.revision, it.sources.map(SourceJson::toModel)) }
                    ?.takeIf { catalogue -> catalogue.sources.distinctBy { it.id }.size == catalogue.sources.size }
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                // The model refuses what makes no sense, such as an address without HTTPS.
                null
            }
    }
}

@Serializable
private class CatalogueJson(
    val schemaVersion: Int,
    val revision: Int,
    val sources: List<SourceJson>,
)

/** Also in the backups, for the sources that the user added. */
@Serializable
internal class SourceJson(
    val id: String,
    val name: Map<String, String>,
    val kind: MapSourceKind,
    val strategy: DownloadStrategy,
    val urls: List<String>,
    val attribution: String,
    val license: String,
    val policy: PolicyJson,
    val date: DateJson? = null,
    val styleFamily: String? = null,
    val tiles: TilesJson? = null,
) {
    fun toModel() =
        MapSource(
            id = MapSourceId(id),
            names = name,
            kind = kind,
            strategy = strategy,
            urls = urls,
            attribution = attribution,
            license = license,
            policy =
                with(policy) {
                    MapSourcePolicy(offlineAllowed, maxZoomOffline, maxBytesPerRegion, requiresApiKey, termsUrl)
                },
            date = date?.let { DatedAddress(it.pattern, it.lookbackDays) },
            styleFamily = styleFamily,
            tiles = tiles?.let { TileServer(it.format, it.averageBytes) },
        )

    companion object {
        fun of(source: MapSource) =
            SourceJson(
                id = source.id.value,
                name = source.names,
                kind = source.kind,
                strategy = source.strategy,
                urls = source.urls,
                attribution = source.attribution,
                license = source.license,
                policy =
                    with(source.policy) {
                        PolicyJson(offlineAllowed, maxZoomOffline, maxBytesPerRegion, requiresApiKey, termsUrl)
                    },
                date = source.date?.let { DateJson(it.pattern, it.lookbackDays) },
                styleFamily = source.styleFamily,
                tiles = source.tiles?.let { TilesJson(it.format, it.averageBytes) },
            )
    }
}

@Serializable
internal class PolicyJson(
    val offlineAllowed: Boolean,
    val maxZoomOffline: Int,
    val maxBytesPerRegion: Long,
    val requiresApiKey: Boolean,
    val termsUrl: String,
)

@Serializable
internal class DateJson(
    val pattern: String,
    val lookbackDays: Int,
)

@Serializable
internal class TilesJson(
    val format: TileFormat,
    val averageBytes: Map<Int, Long>,
)
