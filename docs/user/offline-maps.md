# Offline maps

In the mountains there is often no coverage, so the app does not use maps from the internet while you walk. Download the area before you leave, with a good connection. After that, it works also in airplane mode.

## Download a map

1. Open **More**, **Offline maps**, **Download a map**.
2. The first time, the app offers a map of the whole world with little detail (about 44 MB). It helps you to find your area. You can continue without it.
3. Mark the area: a **Rectangle** that you change by its corners, everything that you see on the **Screen**, or a **Circle** around the centre of the map.
4. Choose what to download:
   - **OpenStreetMap** has the paths, streams, peaks and buildings.
   - **Relief** shades the mountains. It goes below the map.
5. Choose the detail. With 14 you can see the paths. The app tells you how much it takes before you download anything.

If it does not fit, the app tells you why, and offers the most detailed level that does or lets you choose another area.

The download continues with the app closed. If you lose the network, it waits and goes on by itself. You can pause it.

## Your maps

Each map says how much it takes. You can change its name, delete it or, when there is a newer version, update it. The old one stays until the new one is ready. If you uninstall the app, its maps are deleted too.

## Your own maps

**Import a file** copies a `.pmtiles` file from your phone. It can have:

- **Images**, for example a topographic map or an aerial photo.
- **A map with lines and names**, with the layers of [Protomaps](https://docs.protomaps.com/basemaps/layers), version 4.
- **Relief**, with heights in the Terrarium format. If the file does not say that it is one, touch **It is a relief** under its name in the list.

With the free tool [`pmtiles`](https://docs.protomaps.com/pmtiles/cli) you can prepare these files on a computer:

```bash
# A part of a bigger PMTiles file, from the internet or from your disk
pmtiles extract https://example.org/map.pmtiles my-mountains.pmtiles --bbox=0.45,42.55,0.95,42.80

# From an MBTiles file, for example one that you have made with QGIS
pmtiles convert my-map.mbtiles my-map.pmtiles
```

## Another source

In **What to download**, choose **Add another source** to download from a server that is not in the list. You need its address, the text with which it wants to be thanked, and the most detailed level that it allows. If it gives you a key, write `{key}` in the address, in the place of the key: the app asks you for it, keeps it encrypted, and never shows it again.

**Read the terms of the server first.** Many allow you to look at their maps, but not to keep them. For example, the server of openstreetmap.org [does not allow it](https://operations.osmfoundation.org/policies/tiles/).
