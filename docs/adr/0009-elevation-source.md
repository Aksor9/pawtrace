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

Still unknown: the size of a typical region (`pmtiles extract --dry-run` reports it), the resolution of the source used for Spain, and any download limits of either service.

## Recommendation

Option **A**, with C always available. It uses the same format, tooling and extraction path as the base map. Before it enters the catalogue, S7-T01 must confirm its license and attribution text.

Work continues with option A behind the source catalogue, where an elevation source is one replaceable JSON entry. Nothing is downloaded or bundled until the license is confirmed.

## Consequences

If accepted, the catalogue gains one `PMTILES_EXTRACT` source of elevation type, and the app shows its attribution. Its zoom levels above 12 live in separate files, so the extractor must be able to merge archives.
