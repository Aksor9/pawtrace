# `:core:map-ui`

The map as a Compose component, on top of MapLibre Native (ADR-002). It works without network, and draws the offline maps of the phone. Without any, it shows a grid of UTM kilometres and a scale bar.

| Package | What it has |
| --- | --- |
| root | `OfflineMap`, the scale bar, the attribution, the lifecycle of the native view and `LocalOnly`, which refuses every network request |
| `camera` | `MapCameraState`: where the map looks, and the movements that a screen can ask for. `rememberOpenMaps`: which maps are open |
| `content` | `MapContent`: the animals, their tracks and the user, as plain data. `MapTap`: what the user touched |
| `marker` | Pictures of the markers, of the names and of the places |
| `style` | The style of MapLibre as JSON, the data of its layers as GeoJSON, and the fonts |
| `grid` | The UTM grid |

A screen gives `MapContent` and receives `MapTap`. It never sees a type of MapLibre.

## Decisions

- **The age is never hidden.** Each marker shows its age, also when it covers other texts (RNF: "age always visible"). The name gives way when there is no room.
- **The groups show the worst state** of their animals, with its symbol, so that a lost animal cannot hide in a group.
- **The names of the animals are pictures**, because they can have any character, even emoji.
- **Every character has a font**, although it is a blank one, because MapLibre leaves a hole in the map where it lacks a letter. See `MapFonts` and ADR-002.
- **An animal is never under a map.** `BaseMaps` puts the maps in order: ground, relief, names and raster maps. The markers go on top.

## Adding a kind of vector map

Each `styleFamily` of the catalogue has a `VectorStyle`, which says how to draw its layers. `ProtomapsStyle` is the only one now. Its colours are in `MapPalette`, in `:core:designsystem`, and `PaletteTest` checks their contrast.

## `blank.ttf`

A font with no characters, so that MapLibre finds something for those that no other font has. [fontTools](https://github.com/fonttools/fonttools) writes it:

```python
from fontTools.fontBuilder import FontBuilder
from fontTools.ttLib.tables._g_l_y_f import Glyph

font = FontBuilder(1000, isTTF=True)
font.setupGlyphOrder([".notdef"])
font.setupCharacterMap({})
font.setupGlyf({".notdef": Glyph()})
font.setupHorizontalMetrics({".notdef": (0, 0)})
font.setupHorizontalHeader(ascent=800, descent=-200)
font.setupNameTable({"familyName": "Blank", "styleName": "Regular"})
font.setupOS2()
font.setupPost(keepGlyphNames=False)
font.save("blank.ttf")
```

## Tests

The style, the data and the grid are pure logic with unit tests, and the markers have reference screenshots. MapLibre is native code that does not run in Robolectric, so two tests check the real map in an emulator. `RegionMapTest` does it in airplane mode, with a real map of the Aneto:

```bash
./gradlew :core:map-ui:connectedDebugAndroidTest
```
