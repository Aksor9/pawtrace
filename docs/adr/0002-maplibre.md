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

We use the artifact `org.maplibre.gl:android-sdk-opengl`, which renders with OpenGL ES 3.0. The default one, `android-sdk`, renders with Vulkan and its manifest requires Vulkan 1.0, so stores would hide the app from many of the phones that `minSdk 26` promises to support.

## Consequences

We get vector maps, our own styles and local PMTiles without proprietary code.

**Rendering never touches the network.** `:core:map-ui` leaves OkHttp, the HTTP client of MapLibre, out of the build, and `LocalOnly` replaces it with a client that refuses every request and records it. An instrumented test checks that the map asks for nothing. A style that forgets a local file fails in the tests instead of sending the position of the user to a server.

**Glyphs.** The app bundles Noto Sans Regular and Medium for Latin (also Vietnamese), Greek and Cyrillic, with punctuation and currency (REV-14). They come from [protomaps/basemaps-assets](https://github.com/protomaps/basemaps-assets) at commit `028c18f`, with the SIL Open Font License 1.1, which is compatible with GPL-3.0 for bundled fonts. They are 20 files:

| | Size |
| --- | ---: |
| In the repository | 2.0 MB |
| Compressed, as in the APK | 1.1 MB |

MapLibre does not draw a tile at all if it lacks the glyphs of one of its labels. The names of the animals can have any character, even emoji, so the app draws them as pictures with the fonts of the phone and not with these glyphs.

**Sprites.** The markers are also pictures that the app draws at run time, because they combine the colour, the icon and the freshness of each animal. The sprites of the base map arrive with its style (S7-T03).
