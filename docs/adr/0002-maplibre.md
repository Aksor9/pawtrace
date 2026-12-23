# ADR-002: Render maps with MapLibre Native

- **Status:** Accepted

## Context

The map must work with no network, use our own styles and avoid proprietary dependencies.

## Options

- **MapLibre Native Android** 11.7 or later.
- osmdroid: raster maps only.
- Mapsforge: its own map format and limited styling.
- Google Maps: proprietary and incompatible with F-Droid.

## Decision

MapLibre Native Android. Version 11.7 is the minimum because it introduced local PMTiles files.

## Consequences

We get vector maps, our own styles and local PMTiles without proprietary code. We must bundle glyphs and sprites so that rendering never touches the network.
