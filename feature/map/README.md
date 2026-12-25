# `:feature:map`

The live map (SDD §14.3): the animals, the user, the status of the connection and the sortable list. The sheet of an animal, with what the user can ask its collar, is in the package `animal`.

- `MapRoute` is what `:app` shows. It connects `MapViewModel` with `MapScreen` and asks Android for the location.
- `MapScreen` has no logic and gets everything as a `MapUiState`, so the screenshots can draw any situation.
- `MapViewModel` joins the state of the animals (`SubjectStatusMonitor`), the tracks and the position of the user. It moves the camera with `MapUiEffect`.

## Behaviour that is easy to break

- Until the user moves the map, it shows all the animals. After that, it moves only when the user asks or follows an animal.
- The collapsed list always shows the animal in the worst state, whatever the chosen order.
- The direction arrow needs a calibrated compass. Without it there is no arrow, and the card still says the compass point.
- An old position of the user gives no distances, because a wrong distance is worse than none.
- The sheet draws the track without a map, so it works in an area that the user did not download.
- The sensors are on only while the screen is visible.
