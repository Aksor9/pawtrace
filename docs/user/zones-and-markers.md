# Zones and markers

A **zone** is an area for the alerts, such as a farm, a field or a road that the animals must not reach. A **marker** is a place to find later, such as the car. Open them from **More**, **Zones and markers**, or from the layers button of the map.

## Draw a zone

1. Touch **New zone**. The map starts where you are.
2. Choose its shape:
   - **Circle:** move the map until the cross is in the centre, and write how far the edge is.
   - **With corners:** touch each corner on the map, in order around the zone. You can also move the map and touch **Add corner**, which puts it at the cross. **Remove the last one** goes one step back. It needs at least three.
3. Give it a name and touch **Save**.

To put the centre on the car or on another marker, touch its name under **Take the middle of the map to**. The zone takes the place that the marker has now: if you move the marker later, the zone stays.

A zone alone does nothing. Go to **Alerts**, **Add a rule**, **It leaves a zone or enters one**, and choose the zone, whether you want to know when an animal leaves or enters, and which animals. If you want it to watch also when there is no outing, turn off **Only in outings**.

## Import zones from a file

**Import from a file** reads GeoJSON files, which almost any map program of a computer can write. The coordinates have to be in degrees (WGS 84), which is what the format says.

- Each area becomes a zone with the name that it has in the file. An area of several parts becomes one zone for each part.
- Points and lines are ignored, because they are not areas.
- If the app does not understand one of the areas, it adds none and tells you.

## Save them in a file

**Save them all in a file** writes your zones and your markers in a GeoJSON file, to open it with a map program or on another phone. Another PawTrace adds the zones, the round ones too, but not the markers. To take everything to another phone, save a [backup](backups.md).

## Markers

Touch **New marker**, choose what it is and move the map until the cross is on the place. When you leave the car, the map already starts there, so you only have to save.

The alert **It goes too far** can measure from a marker instead of from you. It can also use a marker only while the phone does not know where you are.

## Delete one

Open it and touch **Delete**. If an alert uses it, change or delete that alert first.
