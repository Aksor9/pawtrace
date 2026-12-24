# ADR-009: Elevation source

- **Status:** Proposed. Option A is the provisional working choice; the owner has not decided yet (S0-T10)
- **Date:** 2026-12-23

## Context

Hillshading and elevation gain need a terrain model that can be downloaded by region and used offline (SDD §12.4, REV-15). The map engine reads Terrarium-encoded tiles.

## Options

| | A. Mapterhorn | B. Terrain Tiles on AWS | C. User import only |
| --- | --- | --- | --- |
| Format | Terrarium, lossless WebP, 512 px | Terrarium, PNG | PMTiles supplied by the user |
| Download by region | Yes, `pmtiles extract` on the published archives | Tile by tile | Not applicable |
| Coverage | Global to z12, higher zooms by area | Global | Whatever the user prepares |
| Work for us | Reuses the extractor of S6-T03 | Reuses the XYZ downloader of S6-T04 | Almost none |
| License | Open-data sources with an attribution page; **no single license was stated on the pages we read** | Depends on each source; several require attribution | The user's responsibility |

Sources: [Mapterhorn data access](https://mapterhorn.com/data-access/), [Mapterhorn on Source Cooperative](https://source.coop/mapterhorn/mapterhorn), [Protomaps downloads](https://docs.protomaps.com/basemaps/downloads), [Terrain Tiles on AWS](https://registry.opendata.aws/terrain-tiles) and its [attribution page](https://github.com/tilezen/joerd/blob/master/docs/attribution.md).

**Size of a region in option A**, measured on 2026-12-24 with the extractor of S6-T03 and an area of 65 × 44 km in the Pyrenees:

| Zooms | File | Size |
| --- | --- | --- |
| 0 to 12 | `planet.pmtiles` (356 GB) | 17 MB |
| 13 | `6-32-23.pmtiles` (314 GB) | 38 MB |
| 13 to 14 | the same | 188 MB |
| 13 to 15 | the same | 771 MB |
| 13 to 16 | the same | 2.9 GB |

So the zooms up to 12 cost little, and each one after that multiplies the size by four or five. The app should offer the relief up to zoom 12 by default.

Still unknown: the resolution of the source used for Spain, and any download limits of either service.

## Recommendation

Option **A**, with C always available. It uses the same format, tooling and extraction path as the base map. Before it enters the catalogue, S7-T01 must confirm its license and attribution text.

Work continues with option A behind the source catalogue, where an elevation source is one replaceable JSON entry. Nothing is downloaded or bundled until the license is confirmed.

## Consequences

If accepted, the catalogue gains one `PMTILES_EXTRACT` source of elevation type, and the app shows its attribution. Its zoom levels above 12 live in separate files, so the extractor must be able to merge archives.
