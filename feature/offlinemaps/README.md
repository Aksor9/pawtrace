# `:feature:offlinemaps`

Browse, download, import and manage map regions.

- `list`: the maps of the phone, what they take, and the import of a file. `OfflineMapsRoute` is what `:app` shows in **More**.
- `download`: the area on the map first, and then what to download and with how much detail. `MapDraft` of `:core:domain` keeps the choice, and `MapPlanner` says what it takes and whether it fits.
- `source`: the form of a source of the user. `MapSourceDraft` of `:core:domain` knows its problems.

## Behaviour that is easy to break

- An estimate needs the network and may take some seconds, so an area is measured once for all its details. Moving the control of the detail never measures again.
- An area is measured in dp from the centre of the map, with the north up. That is why the map of this screen does not turn.
- The gestures of the corners win over those of the map. The rest of the rectangle lets them through.
- The draft survives the end of the process. The keys do not: the dialog where the user writes one uses `remember` on purpose, because what `rememberSaveable` keeps ends in the storage of the system without encryption.
- The import lives in `MapImports`, which `:app` creates once, so it goes on when the user leaves the screen.
- The offer of the world map appears only while there is no map with which to find a place. Declining it is remembered while the screen is open.
- Cancelling the update of a map does not ask, because the previous one stays. Cancelling a first download does.
- MapLibre needs a phone, so the tests and the screenshots run in inspection mode, where the map is empty.
