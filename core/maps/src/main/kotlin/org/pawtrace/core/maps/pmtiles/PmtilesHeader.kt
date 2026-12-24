package org.pawtrace.core.maps.pmtiles

import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/** Consecutive bytes of a file. */
data class Section(
    val offset: Long,
    val length: Long,
) {
    init {
        require(offset >= 0 && length >= 0 && offset <= Long.MAX_VALUE - length) { "Section out of range" }
    }

    val end: Long get() = offset + length

    /** A part of this one, whose [part] counts from its start, or `null` if it does not fit. */
    fun inside(part: Section): Section? = if (part.end <= length) Section(offset + part.offset, part.length) else null
}

/** In the order of the codes of the format. */
enum class Compression { UNKNOWN, NONE, GZIP, BROTLI, ZSTD }

/**
 * In the order of the codes of the format.
 *
 * @property signature the first bytes of the images that have some of their own.
 */
enum class TileType(
    private val signature: String = "",
) {
    UNKNOWN,
    MVT,
    PNG("\u0089PNG"),
    JPEG("\u00FF\u00D8\u00FF"),
    WEBP("RIFF"),
    AVIF,
    MLT,
    ;

    /** If [content] can be a tile of this type. */
    internal fun isIn(content: ByteArray): Boolean =
        content.take(signature.length) == signature.toByteArray(Charsets.ISO_8859_1).toList()
}

/**
 * The first bytes of a PMTiles file, which say where everything else is
 * ([specification](https://github.com/protomaps/PMTiles/blob/main/spec/v3/spec.md)).
 */
data class PmtilesHeader(
    val root: Section,
    val metadata: Section,
    val leaves: Section,
    val tiles: Section,
    /** How many tiles can be asked for. Zero means unknown, as in the next two. */
    val addressedTiles: Long,
    val tileEntries: Long,
    /** How many are different. */
    val tileContents: Long,
    /** The tiles are in the order of their numbers, so the ones of an area are close. */
    val isClustered: Boolean,
    /** Of the directories and the metadata. */
    val internalCompression: Compression,
    val tileCompression: Compression,
    val tileType: TileType,
    val minZoom: Int,
    val maxZoom: Int,
    val bounds: BoundingBox,
    val centerZoom: Int,
    val center: LatLonE7,
) {
    init {
        require(minZoom <= maxZoom && minZoom in TileCoord.ZOOMS && maxZoom in TileCoord.ZOOMS) { "Zoom out of range" }
    }

    /**
     * Tells apart the maps that a source publishes one after another. Any change in their content changes the
     * length of something.
     */
    fun version(): String =
        ByteBuffer
            .wrap(MessageDigest.getInstance("SHA-256").digest(encode()))
            .getLong()
            .toHexString()

    internal fun encode(): ByteArray {
        val buffer = ByteBuffer.allocate(SIZE).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put(MAGIC).put(VERSION)
        listOf(root, metadata, leaves, tiles).forEach { buffer.putLong(it.offset).putLong(it.length) }
        buffer.putLong(addressedTiles).putLong(tileEntries).putLong(tileContents)
        buffer.put(if (isClustered) 1 else 0)
        listOf(internalCompression.ordinal, tileCompression.ordinal, tileType.ordinal, minZoom, maxZoom)
            .forEach { buffer.put(it.toByte()) }
        buffer.putInt(bounds.southWest.lonE7).putInt(bounds.southWest.latE7)
        buffer.putInt(bounds.northEast.lonE7).putInt(bounds.northEast.latE7)
        buffer.put(centerZoom.toByte()).putInt(center.lonE7).putInt(center.latE7)
        return buffer.array()
    }

    companion object {
        const val SIZE: Int = 127
        internal const val VERSION: Byte = 3
        internal val MAGIC: ByteArray = "PMTiles".encodeToByteArray()

        /** @throws UnreadablePmtiles if these bytes are not a header that the app understands. */
        internal fun parse(bytes: ByteArray): PmtilesHeader {
            if (bytes.size < SIZE || !bytes.copyOf(MAGIC.size).contentEquals(MAGIC)) malformed("No header")
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            buffer.position(MAGIC.size)
            if (buffer.get() != VERSION) unsupported("Another version")
            return checked { buffer.header() }
        }

        private fun ByteBuffer.header(): PmtilesHeader =
            PmtilesHeader(
                root = section(),
                metadata = section(),
                leaves = section(),
                tiles = section(),
                addressedTiles = long,
                tileEntries = long,
                tileContents = long,
                isClustered = code() == 1,
                internalCompression = Compression.entries.getOrElse(code()) { Compression.UNKNOWN },
                tileCompression = Compression.entries.getOrElse(code()) { Compression.UNKNOWN },
                tileType = TileType.entries.getOrElse(code()) { TileType.UNKNOWN },
                minZoom = code(),
                maxZoom = code(),
                bounds = BoundingBox(southWest = latLon(), northEast = latLon()),
                centerZoom = code(),
                center = latLon(),
            )

        private fun ByteBuffer.section() = Section(offset = long, length = long)

        private fun ByteBuffer.code(): Int = get().toUByte().toInt()

        /** The longitude goes first. */
        private fun ByteBuffer.latLon(): LatLonE7 {
            val longitude = int
            return LatLonE7(latE7 = int, lonE7 = longitude)
        }
    }
}
