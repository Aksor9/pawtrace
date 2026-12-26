# Make your own maps

The app can [download maps](offline-maps.md) by itself. This page is for whoever wants another one: a larger area, one that the server does not have, or a paper map. You need a computer. The result is always a `.pmtiles` file that you copy to the phone and open with **More**, **Offline maps**, **Import a file**.

## Cut a part of a larger map

The fastest way. The free tool [`pmtiles`](https://docs.protomaps.com/pmtiles/cli) takes only the area that you want, without downloading the rest:

```bash
pmtiles extract https://build.protomaps.com/20261225.pmtiles my-mountains.pmtiles --bbox=0.45,42.55,0.95,42.80 --maxzoom=14
```

- The date is that of one of the [daily maps of the world of Protomaps](https://maps.protomaps.com/builds/), which are there only for some days. Choose a recent one.
- The four numbers are the west, the south, the east and the north. You can read them on [bboxfinder.com](http://bboxfinder.com).
- To see how much it takes before you download it, add `--dry-run`.

## Build it from OpenStreetMap

With [Planetiler](https://github.com/onthegomap/planetiler) you make the map from the data of OpenStreetMap, so it can have what somebody drew yesterday. You need Java 21 or later and [Maven](https://maven.apache.org), and these are [the steps of Protomaps](https://docs.protomaps.com/basemaps/build):

1. Download the data of your area from [Geofabrik](https://download.geofabrik.de) or [SliceOSM](https://slice.openstreetmap.us). It is a file that ends in `.osm.pbf`.
2. Prepare the program:

    ```bash
    git clone https://github.com/protomaps/basemaps
    cd basemaps/tiles
    mvn clean package
    ```

3. Build the map:

    ```bash
    mkdir -p data/sources
    cp my_area.osm.pbf data/sources/
    java -jar target/protomaps-basemap-HEAD-with-deps.jar --area=my_area --download
    ```

The app draws the layers of Protomaps, version 4. A map with other layers, for example those of OpenMapTiles, opens but has nothing to draw.

## From a paper map or an aerial photo

Give coordinates to the image with [QGIS](https://qgis.org), save it as MBTiles with **Generate XYZ tiles (MBTiles)**, and convert it:

```bash
pmtiles convert my-map.mbtiles my-map.pmtiles
```

Look at who has the rights of the map before you share it.

## Check it

`pmtiles show my-map.pmtiles` says its area, its levels of detail and its kind. The app also checks each file before it accepts it, and tells you what is wrong.
