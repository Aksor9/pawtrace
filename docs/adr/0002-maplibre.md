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

**Glyphs.** MapLibre does not draw a tile at all if it lacks the glyphs of one of its labels, so every character needs a place (REV-14). Nothing is downloaded for that:

| Alphabet | Where its letters come from |
| --- | --- |
| Latin (also Vietnamese), Greek, Cyrillic, Hebrew, Arabic, punctuation, currency and arrows | Noto Sans Medium, in the app |
| Chinese, Japanese and Korean | MapLibre draws them with the font of the phone |
| 19 more, such as Devanagari, Thai, Georgian or Tibetan | The Noto fonts of Android in `/system/fonts`, through the property [`font-faces`](https://maplibre.org/maplibre-style-spec/font-faces/) of the style |
| What no font has | `fonts/blank.ttf`, a font without letters: the character is missing, and the tile is drawn |

The bundled glyphs come from [protomaps/basemaps-assets](https://github.com/protomaps/basemaps-assets) at commit `028c18f`, with the SIL Open Font License 1.1, which is compatible with GPL-3.0 for bundled fonts. They are 13 files with 1.3 MB. Arabic and Hebrew are bundled because MapLibre writes them backwards when they come from `font-faces`.

The plan was to download the glyphs of other alphabets with each region. The fonts of the phone make that unnecessary: no more servers to depend on, and an imported file works the same as a downloaded one. A manufacturer can leave out some of those fonts. Then the names in that alphabet are blank, and the rest of the map is still there.

The base map uses one weight and no italics, which would double the size of the glyphs. The names of the animals can have any character, even emoji, so the app draws them as pictures with the fonts of the phone.

**Sprites.** There are no sprite files. The markers and the symbols of the places (huts, springs, caves) are vector icons that the app draws at run time, with the colours of the theme and the density of the screen. The symbols come from Material Design Icons, as the rest of the icons.
