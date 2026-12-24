# `:core:map-ui`

The map as a Compose component, on top of MapLibre Native (ADR-002). It works without network and without regions: then it shows a grid of UTM kilometres and a scale bar.

| Package | What it has |
| --- | --- |
| root | `OfflineMap`, the scale bar, the lifecycle of the native view and `LocalOnly`, which refuses every network request |
| `camera` | `MapCameraState`: where the map looks, and the movements that a screen can ask for |
| `content` | `MapContent`: the animals, their tracks and the user, as plain data. `MapTap`: what the user touched |
| `marker` | Pictures of the markers and of the names |
| `style` | The style of MapLibre as JSON, and the data of its layers as GeoJSON |
| `grid` | The UTM grid |

A screen gives `MapContent` and receives `MapTap`. It never sees a type of MapLibre.

## Decisions

- **The age is never hidden.** Each marker shows its age, also when it covers other texts (RNF: "age always visible"). The name gives way when there is no room.
- **The groups show the worst state** of their animals, with its symbol, so that a lost animal cannot hide in a group.
- **The names are pictures**, because they can have characters that the bundled glyphs lack, and MapLibre would then draw nothing in that area.

## Tests

The style, the data and the grid are pure logic with unit tests, and the markers have reference screenshots. MapLibre is native code that does not run in Robolectric, so `OfflineMapTest` checks the real map in an emulator:

```bash
./gradlew :core:map-ui:connectedDebugAndroidTest
```
