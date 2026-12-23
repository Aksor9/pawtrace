# ADR-003: Store every offline region as a local PMTiles file

- **Status:** Accepted

## Context

Regions come from different sources: remote PMTiles archives, tile servers and files that the user imports. MapLibre's own offline packs do not support PMTiles sources.

## Options

- One local PMTiles file for each region, whatever its source.
- MapLibre's offline region database.

## Decision

Every download or import ends as a local PMTiles file, loaded with `pmtiles://file://`.

## Consequences

There is a single rendering path, and a region is one file that can be copied or deleted. We have to write a PMTiles extractor and writer.
