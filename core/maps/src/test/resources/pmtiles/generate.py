"""Writes the reference files with the library of the authors of the format: pip install pmtiles==3.8.2"""
import hashlib
from pathlib import Path

from pmtiles.tile import Compression, TileType, tileid_to_zxy, zxy_to_tileid
from pmtiles.writer import write

HERE = Path(__file__).parent


def generate(name, max_zoom, content):
    header = {
        "tile_type": TileType.UNKNOWN,
        "tile_compression": Compression.NONE,
        "min_lon_e7": 8_000_000,
        "min_lat_e7": 426_000_000,
        "max_lon_e7": 9_000_000,
        "max_lat_e7": 427_000_000,
        "center_zoom": 3,
        "center_lon_e7": 8_500_000,
        "center_lat_e7": 426_500_000,
    }
    with write(HERE / name) as writer:
        for tile_id in range(zxy_to_tileid(max_zoom + 1, 0, 0)):
            data = content(tile_id)
            if data:
                writer.write_tile(tile_id, data)
        writer.finalize(header, {"name": name, "attribution": "Nobody"})


def coordinates(tile_id):
    """Its own coordinates, except the south, which is sea, and the tile 4/0/0, which is not there."""
    z, x, y = tileid_to_zxy(tile_id)
    if (z, x, y) == (4, 0, 0):
        return None
    return b"sea" if z > 0 and y >= 2 ** (z - 1) else f"{z}/{x}/{y}".encode()


def mixed(tile_id):
    """One of 64 contents, in an order that does not compress well, so that the file needs leaf directories."""
    k = hashlib.sha256(str(tile_id).encode()).digest()[0] % 64
    return bytes([k]) * (k + 1)


generate("one-directory.pmtiles", 4, coordinates)
generate("leaf-directories.pmtiles", 7, mixed)
