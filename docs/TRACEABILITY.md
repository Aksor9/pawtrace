# Traceability

What verifies each requirement of the [SDD](SDD.md), those of section 20.8 included.

- A row names the tests that would fail if the requirement stopped being true. There can be more: these are the most direct ones. A name without a colon is a whole class, most often one that takes pictures of the screens.
- `TraceabilityTest` checks this file: every requirement is here with its priority, every test exists, and every **M** (must) and **S** (should) has at least one. When you add a requirement or change the name of a test, change it here too.
- What only a phone, a radio or a person can verify says where it is written. The tests with real collars wait for the candidate to v1.0.
- The most important requirements have tests with the real firmware (`RealFirmwareTest`, `RemoteFirmwareTest`), which run only by hand: see [Compatibility](COMPATIBILITY.md).

## Connection

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-CON-01 | M | Discover gateways over BLE, filtering by the service UUID of the protocol profile | `PhoneScannerTest: it lists the nodes in the order in which it hears them`<br>`PhoneScannerTest: it only listens to nodes, and until nobody looks`<br>`MeshtasticGatewayTest: a search lasts what the settings say, and shows it while there is no connection`<br>`GatewaysTest: a search can stop, and says when it found nothing` |
| RF-CON-02 | M | Connect over BLE with PIN pairing and MTU negotiation | `BleLinkTest: it opens in the order that the node needs`<br>`BleLinkTest: a wrong PIN has its own reason`<br>`GatewaysTest: after a wrong PIN it can try again`<br>`ConnectionManagerTest: a wrong PIN is not tried again until the user does` |
| RF-CON-03 | S | Connect over TCP to a configurable host and port | `TcpLinkTest: messages travel in frames of the profile`<br>`GatewaysTest: a node of the local network needs a valid port`<br>`LocalNetworkTest: since Android 17 the user has to allow it` |
| RF-CON-04 | C | Connect over USB serial with a configurable speed | Not built. It is a "could", and no task of the plan has it. |
| RF-CON-05 | M | Save several gateways, with a default one and automatic connection on opening | `ConnectionPolicyTest: it connects to the default gateway without asking`<br>`GatewaysTest: the user chooses among the saved ones` |
| RF-CON-06 | M | Automatic reconnection with configurable exponential backoff (minimum, maximum, jitter) | `ReconnectDelayTest: each wait is longer than the last one, up to the maximum`<br>`ReconnectDelayTest: the jitter spreads the waits, but never beyond the maximum`<br>`ReconnectDelayTest: it notices in time that the gateway is near again`<br>`ConnectionManagerTest: there is no limit of attempts` |
| RF-CON-07 | M | Connection state visible at all times | `ConnectionManagerTest: the user sees each step`<br>`ConnectionMachineTest: it counts the attempts that failed until one works`<br>`AppNavigationTest: the state of the connection opens the gateways, and going back leads to the map`<br>`TrackingNotificationsTest: it tells how the connection goes` |
| RF-CON-08 | M | Full handshake with a timeout and validation of the gateway configuration | `MeshSessionTest: a handshake that stops is a failure`<br>`MeshSessionTest: it says what the gateway needs before it can work`<br>`ConnectionManagerTest: a gateway without a region is connected but not ready`<br>`GatewaysTest: each problem of the gateway says how to solve it` |
| RF-CON-09 | M | Keep the connection in the background through a foreground service | `MeshForegroundServiceTest: it goes to the foreground at once, and Android has to start it again if it dies`<br>`CollarTrackingTest: an outing starts the service when the app is on screen, and its end stops it`<br>`ConnectionPolicyTest: during an outing it stays connected`<br>`UserTrackTest: withTheScreenOffTheAppStoresWhereTheUserGoes` |
| RF-CON-10 | S | Contextual help for typical failures | `GatewaysTest: it helps after the second failure, according to how the node is reached`<br>`GatewaysTest: each cause that the user has to solve says how` |
| RF-CON-11 | M | Gateway status visible: battery, channel utilisation, and its GPS as a backup for the user's position | `GatewayMonitorTest: it shows the battery and the channel of the connected node`<br>`UserLocatorTest: without a phone position, that of the node is used, and it says so`<br>`UserLocatorTest: a node with a fixed position does not go with the user`<br>`GatewayWithTheUserTest: without a phone position, distances are measured from the gateway, and it says so` |

## Nodes

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-NOD-01 | M | Database of heard nodes: ID, names, model, role, last heard, SNR, RSSI, hops, battery and last position | `IngestionPipelineTest: nodes are updated, what is not used is counted and commands are for others`<br>`IngestionPipelineTest: telemetry is stored and updates the battery of the node`<br>`NodeDirectoryTest: it joins each node with who wears it now and where it was`<br>`PawTraceStorageTest: everything is still there after opening the file again` |
| RF-NOD-02 | M | Node list that can be filtered and sorted | `NodeSelectionTest: each filter leaves its own`<br>`NodeSelectionTest: the user chooses the order, and what a node does not say goes last`<br>`NodesTest: the list can be filtered and ordered` |
| RF-NOD-03 | S | Hide other people's nodes | `NodesTest: a node of someone else can be hidden`<br>`DiagnosticsTest: a hidden node can be shown again`<br>`NodeSelectionTest: without filters it shows all but the hidden ones, the last heard first` |
| RF-NOD-04 | C | Technical sheet of the node | `NodesTest: the sheet says what the node can do, and what is unknown` |

## Animals

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-ANI-01 | M | Create, edit and delete an unlimited number of animals: name, species, colour, icon, photo, notes and identification data | `EditSubjectTest: everything about an animal can be changed`<br>`EditSubjectTest: deleting an animal needs a second touch`<br>`BundledScenariosTest: the herd has one hundred animals with their own names`<br>`SpeciesTest: a species can be added` |
| RF-ANI-02 | M | Assign and reassign a tracker to an animal | `NodesTest: a node goes from one animal to another only after accepting`<br>`SubjectEditorTest: the collar changes only from now on`<br>`IngestionPipelineTest: an old position belongs to whoever wore the collar then`<br>`MigrationTest: from 1 to 2, an animal keeps its collar` |
| RF-ANI-03 | M | Parameters per animal that inherit from the global ones: expected interval, stale threshold, alert distance, low battery | `SettingsTest: a subject inherits what it does not change and says where each value comes from`<br>`SubjectDraftTest: an inherited setting follows the global one`<br>`EditSubjectTest: each setting says where it comes from, and can go back to the general one` |
| RF-ANI-04 | S | Groups of animals to filter and apply rules | `GroupsTest: a group needs a name, and can have any of the animals`<br>`SubjectsTest: a group filters the list until it is touched again`<br>`AlertRulesTest: the length of the leash is that of the rule, the animal or the settings, in this order` |
| RF-ANI-05 | S | Archive an animal without deleting its history | `SubjectEditorTest: an archived animal keeps its history but not its collar, and comes back without it`<br>`SubjectStatusMonitorTest: archived animals are not there`<br>`GroupsTest: the archive has only the archived animals, and opens them` |
| RF-ANI-06 | S | Accessible colour validation | `ColorCheckTest: a colour has to stand out over every background`<br>`ColorCheckTest: there is a visible colour close to any other`<br>`EditSubjectTest: a colour that is hard to see brings a warning and a similar one` |

## Map

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-MAP-01 | M | Marker per animal with its colour, icon, optional name and age | `GeoJsonTest`<br>`SubjectStatusMonitorTest: a new position changes the state at once`<br>`MarkerScreenshotTest`<br>`MarkerLatencyTest` |
| RF-MAP-02 | M | Marker style according to freshness, not through colour alone | `MarkerScreenshotTest`<br>`FreshnessTest: silence goes through delayed and stale, and a new position recovers`<br>`TextsTest: every state has its own name` |
| RF-MAP-03 | M | Position and heading of the user | `PhoneLocationSourceTest: before Android 12 it uses the GPS`<br>`PhoneHeadingSourceTest: the north is the true one`<br>`PhoneHeadingSourceTest: it is the same flat, tilted or upright`<br>`UserLocatorTest: the phone knows it, and an old place is not the place of the user` |
| RF-MAP-04 | M | Track of each animal with configurable duration and point simplification | `SubjectTracksTest: it has the last half hour, oldest first`<br>`SubjectTracksTest: points that change nothing are not drawn`<br>`ShapesAndFormatsTest: simplifying keeps the corners and bounds the error` |
| RF-MAP-05 | M | Uncertainty circle of the position | `PositionUncertaintyTest: with DOP the radius is that of the GPS`<br>`PositionUncertaintyTest: truncation adds its own radius`<br>`PositionUncertaintyTest: without DOP the accuracy is unknown, whatever the precision bits`<br>`PrivacyTruncationTest: the real position is always inside the radius`<br>`MapScreenTest: a position without error data says so` |
| RF-MAP-06 | M | Bottom sheet with the list of animals: distance, bearing, age and battery | `MapViewModelTest: it knows how far each animal is and in which direction`<br>`MapViewModelTest: the user chooses the order`<br>`MapViewModelTest: touching a row centres the animal and shows its card`<br>`MapScreenTest: the collapsed list shows the animal in the worst state` |
| RF-MAP-07 | M | Camera controls: centre on me, fit all, follow an animal | `MapScreenTest: every control works with one touch and has a name`<br>`MapViewModelTest: the map follows an animal until the user moves it`<br>`MapViewModelTest: centre on me does what is possible`<br>`MapViewModelTest: see all includes the user` |
| RF-MAP-08 | S | Switchable layers: base, relief, tracks, geofences, unassigned nodes | `MapViewModelTest: the user turns off what is not needed, and it stays off`<br>`MapScreenTest: each layer has its switch, and the places their link` |
| RF-MAP-09 | S | Configurable coordinate format: decimal, degrees-minutes-seconds and UTM | `UtmTest`<br>`CoordinatesTest: each format says the same place`<br>`AnimalScreenTest: its coordinates can be copied as the user reads them` |
| RF-MAP-10 | S | Measure the distance between two points | `GeodesyTest: distances match published values`<br>`GeodesyTest: lines across half the world match the reference`<br>`MeasureTest: it says how far the middle of the map is and which way, also after the death of the app`<br>`MeasureTest: it measures from the point that the user fixes` |
| RF-MAP-11 | C | User markers: car, meeting point, shelter | `EditPlaceTest: a new marker is named after what it is`<br>`PlaceKeeperTest: the zones that go to a file come back in another phone`<br>`AlertRulesTest: the leash can be tied to a marker` |
| RF-MAP-12 | M | Map usable without downloaded regions | `OfflineMapTest: without_network_nor_regions_it_shows_a_grid_and_asks_for_nothing`<br>`UtmGridTest: lines are on whole metres of the UTM grid`<br>`ScaleBarTest: it takes the longest round distance that fits` |

## Offline maps

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-OFF-01 | M | JSON source catalogue: bundled with the app, updatable from a configurable URL and extensible by the user | `CatalogueMapSourceRegistryTest: a catalogue that is not valid is rejected, and the previous one stays`<br>`CatalogueMapSourceRegistryTest: the sources of the user are there the next time`<br>`MapCatalogueTest: the catalogue of the app`<br>`AddSourceTest: a server of tiles` |
| RF-OFF-02 | M | Download a region: area selection, maximum zoom, size estimate, and check of space and of the source's policy | `PmtilesExtractorTest: the size with each detail is that of its file`<br>`MapPlannerTest: if a map is over the limit of its source, it says how much detail fits`<br>`MapPlannerTest: without space in the phone nothing fits`<br>`XyzTileDownloaderTest: it never goes beyond the policy of the source`<br>`DownloadMapTest: the size is known before the download, and changes with the detail` |
| RF-OFF-03 | M | Two download strategies depending on the source: PMTiles extraction by HTTP ranges, and tile package | `PmtilesExtractorTest: it takes the same as the official tool`<br>`XyzTileDownloaderTest: it makes one map with all the tiles`<br>`RegionMapTest` |
| RF-OFF-04 | M | Background downloads, resumable, with pause, cancel and retries | `MapDownloadTest: if it is cut half-way, it continues where it was`<br>`MapDownloadsTest: when the app starts, it goes on with what was pending`<br>`MapDownloadWorkerTest: without network it pauses, and goes on when it is back`<br>`MapDownloadWorkerTest: the user pauses it and it does not go on alone`<br>`MapDownloadWorkerTest: it can be cancelled before it starts and while it downloads` |
| RF-OFF-05 | M | Import `.pmtiles` files from the system file picker | `ContentMapImporterTest: a map of Protomaps is ready, with its name and its thanks`<br>`ContentMapImporterTest: what is not a map leaves nothing behind`<br>`OfflineMapsTest: a file that is not a map is explained, and only one is imported at a time` |
| RF-OFF-06 | M | Manage regions: list, rename, see size, update and delete | `OfflineMapsTest: a map can be renamed and deleted`<br>`OfflineMapsTest: it shows the room that the maps take`<br>`MapDownloadsTest: an old map is outdated when its source has another one`<br>`MapDownloadsTest: deleting removes the region and everything of it` |
| RF-OFF-07 | S | Relief layer from a downloadable elevation source | `RegionMapTest`<br>`StyleComposerTest: the relief goes under the names, and the animals over everything`<br>`DownloadMapTest: the relief is one more map, with its own size` |
| RF-OFF-08 | M | Visible attribution of each active source | `AboutTest: the page about the app thanks the authors of the maps and leads to the licenses`<br>`ContentMapImporterTest: a map of Protomaps is ready, with its name and its thanks`<br>`MapCatalogueTest: what is not valid` |
| RF-OFF-09 | S | Bundled styles (light, dark, high contrast) with packaged fonts and icons | `StyleComposerTest: it does not refer to anything on the internet`<br>`StyleComposerTest: every font is in the app`<br>`LocalOnlyTest: every request fails for good, so that it is not repeated` |
| RF-OFF-10 | C | Suggest a download when an outing starts in an area without a map | `OutingChecksTest: the map has to be of this place` |

## Alerts

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-ALR-01 | M | Rule for maximum distance from the user (virtual leash) per animal or group | `AlertRulesTest: the leash says how far, and from where`<br>`AlertRulesTest: the length of the leash is that of the rule, the animal or the settings, in this order`<br>`AlertLifecycleTest: it ends when two positions are below the hysteresis`<br>`ScenarioAlertsTest: a dog that gets lost gives a leash alert, and then one of no signal` |
| RF-ALR-02 | M | Stale position rule: no position for X minutes | `AlertRulesTest: a silence is a warning after 5 positions and critical after 15`<br>`AlertMonitorTest: silence is noticed although nothing arrives`<br>`ScenarioAlertsTest: a factory collar that keeps its pace is never without signal` |
| RF-ALR-03 | M | Low collar battery rule | `AlertRulesTest: the battery warns once, and needs some charge to end`<br>`AlertRulesTest: a rule can have its own battery level` |
| RF-ALR-04 | M | Rule for losing the gateway connection during an outing | `AlertRulesTest: the gateway warns after two minutes, and there is one alert for all the animals`<br>`AlertMonitorTest: a cut of the connection counts from its beginning, whatever the attempts`<br>`ScenarioAlertsTest: of four cuts of the gateway, only the long one is an alert, and none is the fault of the animals` |
| RF-ALR-05 | S | Fixed geofence, circular or polygonal: exit or enter | `AlertRulesTest: an animal can leave a geofence or enter it`<br>`ShapesAndFormatsTest: a polygon with slanted sides`<br>`EditPlaceTest: a polygon needs three corners`<br>`PlacesTest: the zones of a file join the others` |
| RF-ALR-06 | C | Sustained abnormal speed | `AlertRulesTest: running is an alert only if it lasts`<br>`AlertRulesTest: a jump of the GPS is not a run` |
| RF-ALR-07 | M | Notifications with Android channels per severity, configurable sound and vibration | `AlertNotificationsTest: each severity has its channel, and only the first one is silent`<br>`AlertNotificationsTest: only a critical one covers the lock screen, and only if the user wants it`<br>`AlertNotificationsTest: the sound of each severity is in the settings of the phone` |
| RF-ALR-08 | M | Configurable hysteresis and debounce | `AlertLifecycleTest: an animal that goes around the limit gives a single alert`<br>`AlertLifecycleTest: it does not start again until the cooldown ends`<br>`AlertLifecycleTest: the number of positions to confirm is a setting` |
| RF-ALR-09 | M | Acknowledge and snooze alerts, logged in the outing | `AlertLifecycleTest: a snoozed alert is said again at its time, and a critical one repeats from then on`<br>`AlertMonitorTest: an acknowledgement removes the notification, and what is worse shows it again`<br>`AlertsTest: the log tells how each alert ended` |
| RF-ALR-10 | S | Repeat critical alerts until they are acknowledged | `AlertLifecycleTest: a critical one repeats every minute until someone answers`<br>`AlertLifecycleTest: each repetition says the distance of now` |
| RF-ALR-11 | M | Prolonged immobility alert: the animal does not move beyond a radius for some time and is far from the user | `StillnessTest: it warns once the time has passed, and says since when and how far`<br>`StillnessTest: an animal that rests next to the user is fine`<br>`ScenarioAlertsTest: a collar that falls off is an alert, and a dog that walks is not` |

## Search

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-GUI-01 | M | Navigation screen: bearing arrow relative to the phone's orientation, distance, height difference and age | `AnimalSearchTest: it says how far the animal is and which way`<br>`AnimalSearchTest: it says how much higher the animal is, if both heights are known`<br>`NavigateScreenTest: the arrow stops while the compass is not reliable`<br>`CompassTest: it stops at the last heading that was reliable` |
| RF-GUI-02 | M | Movement vector estimated from the track | `MovementTest: an animal that walks has a direction and a speed`<br>`MovementTest: with two positions it says nothing` |
| RF-GUI-03 | S | Signal meter (SNR and RSSI) with trend for the close search | `CollarSignalTest: its level goes from hardly heard to next to the user`<br>`CollarSignalTest: it says if the user gets closer or moves away` |
| RF-GUI-04 | S | Contextual search suggestions | `AnimalSearchTest: a silent collar needs a high place, and then the last position`<br>`AnimalSearchTest: without its way, the user looks around at the last position`<br>`AnimalSearchTest: a strong signal means close, also without the position of the user` |
| RF-GUI-05 | S | Share the last position as text | `PositionShareTest: it says who, when and where in the ways that a rescue team asks for`<br>`PositionShareTest: the user chooses the app` |

## Orders to the collars

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-ACT-01 | M | Request position now | `CommandSchedulerTest: a position request goes from the queue to its answer`<br>`CommandSchedulerTest: without news from the collar, the wait has an end`<br>`CommandTextTest: each status and each wait say something different`<br>`SimulatedCommandsTest: the collar answers with its position, and then it rests` |
| RF-ACT-02 | S | Ring the collar | `CommandSchedulerTest: ringing sends the bell, and ends when the mesh confirms it`<br>`CollarControlTest: only a model that is known to sound can ring`<br>`SimulatedCommandsTest: the collar confirms that it rings` |
| RF-ACT-03 | S | Remote search mode: change the collar's position interval through PKC administration, with automatic restoration | `IntervalKeeperTest: a search reads, changes, confirms, and ends by itself`<br>`SimulatedIntervalsTest: normal, search, restoring, normal`<br>`RemoteFirmwareTest: a collar changes its pace, and goes back to its own`<br>`FoundAnimalsTest: its collar slows down and only its alerts are quiet` |
| RF-ACT-04 | M | Transmission budget | `CommandPlanTest: the budget says until when it does not send more`<br>`CommandSchedulerTest: the budget stops the next one, and explains it`<br>`CommandTextTest: the budget explains why it waits and for how long` |
| RF-ACT-05 | M | Turn search mode on and off with one tap, per animal or for all, with a visible timer | `MapViewModelTest: a search for all goes on until the last one ends`<br>`NavigateScreenTest: the search starts and ends next to the arrow`<br>`AppAlertIntentsTest: the search starts on the map, where the user sees how it goes`<br>`ComponentTest: it says when a collar is faster than normal, and if it has confirmed it`<br>`AnimalScreenTest: its search starts and ends in its sheet` |
| RF-ACT-06 | S | Automatic activation of search mode on a critical alert | `SearchModeTest: a critical alert starts it only if the user wants, and only once`<br>`AlertWatchTest: a critical alert makes the collar faster, if the user wants` |
| RF-ACT-07 | S | Outing mode: intermediate interval during outings to improve the statistics, restored at the end | `IntervalKeeperTest: an outing changes the collars that the user chose, and gives them back`<br>`OutingModeTest: it says what an outing costs to the collar that the animal wears`<br>`NewOutingTest: before a collar is faster, the user knows what it costs`<br>`SimulatedIntervalsTest: normal, outing, search until its time ends, outing, normal` |

## Set up of the nodes

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-PRV-01 | S | Editable configuration templates: tracker, gateway and repeater | `SetupPlanTest: a template has a setting for each thing that it can write, and only for them`<br>`SetupPlanTest: the node keeps what the user takes out of the template`<br>`EditTemplateTest: what the user turns off is not written` |
| RF-PRV-02 | S | Apply a template to a connected node, with a diff view and a transactional write | `SetupPlanTest: each change says how it was and how it will be`<br>`NodeSetupTest: it says that the write failed, and it can be tried again`<br>`NodeSetupTest: after a write it waits until the node has restarted`<br>`RealFirmwareTest: its configuration changes, and stays after it restarts` |
| RF-PRV-03 | S | Register the gateway's public key as an admin key of the collar | `RemoteFirmwareTest: a collar that the app sets up is heard and obeys at once`<br>`CollarSetupTest: the collar gets the region, the network and the administrator of the node of the user` |
| RF-PRV-04 | S | Generate a private channel with a random 256-bit key | `GroupChannelsTest: a new channel has a random key of 256 bits`<br>`GroupChannelsTest: the key never appears in the logs` |
| RF-PRV-05 | M | Validate compatibility between gateway and trackers: region, preset and channel, and that the channel is private (§9.8) | `SetupPlanTest: it says exactly why a node does not hear the group`<br>`OutingChecksTest: a collar with another key is not to be trusted`<br>`ChannelHashTest: everyone can read a channel with a key of the firmware or without one` |
| RF-PRV-06 | S | Copy of each collar's configuration and restoration after a reset | `CollarSetupTest: a collar that was reset recovers its whole configuration`<br>`CollarCopyTest: a collar has lost its configuration if it has no region or obeys nobody that it knew`<br>`CollarCopyTest: it has neither the network nor the secrets` |
| RF-PRV-07 | S | Hardware registry as data: capabilities of each model (buzzer, GPS, radio at rest, battery curve) | `JsonHardwareRegistryTest: a new model needs only a file`<br>`JsonHardwareRegistryTest: an invalid file is rejected with its field` |
| RF-PRV-08 | M | Bluetooth security of the nodes: random PIN stored as a secret, or Bluetooth disabled after provisioning | `SetupPlanTest: no node keeps the PIN of the factory, whatever it is for`<br>`NodePinsTest: each node gets another PIN of six digits, which is never that of the factory`<br>`CollarSetupTest: no node of the group keeps the PIN of the factory, and the phone knows that of each one`<br>`CollarSetupTest: the Bluetooth of a collar is turned off if the user wants, and only when it obeys by radio` |
| RF-PRV-09 | S | Network mode chosen during provisioning: shared public mesh or isolated network | `SetupPlanTest: the network mode decides where every node of the group talks`<br>`CollarSetupTest: a new collar ends in the mesh of the group, in both network modes` |

## Outings

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-SAL-01 | M | Start and end outings, with a prior checklist | `OutingChecksTest: the gateway is green when it is connected, and yellow if its battery is low`<br>`OutingChecksTest: an animal is green with a collar that has just said where it is`<br>`OutingChecksTest: the map has to be of this place`<br>`NewOutingTest: each thing that is missing says what to do`<br>`OutingKeeperTest: an outing starts now and is the active one` |
| RF-SAL-02 | M | Persist every received position, with or without an outing, with configurable retention | `IngestionStressTest`<br>`IngestionPipelineTest: of a node that nobody wears only the last position is stored`<br>`DataRetentionTest: each kind of record lives as long as the settings say`<br>`RoomOldRecordsTest: positions go away, except those of an outing and the last one of each animal` |
| RF-SAL-03 | M | Outing summary | `OutingJournalTest: it tells how far each animal went, how long it lasted and what happened`<br>`OutingsTest: the summary says how far each animal went and how good the numbers are` |
| RF-SAL-04 | S | Replay of the history over time | `ReplayTest: an animal is where it was heard for the last time, with the age of then`<br>`ReplayTest: the speed stays between its limits` |
| RF-SAL-05 | M | Recovery after a crash | `ProcessDeathTest: afterTheDeathOfTheProcessTheOutingGoesOnOrTheUserKnows`<br>`ProcessDeathTest: withoutPermissionTheUserKnowsThatTheTrackingStopped`<br>`ConnectionPolicyTest: an outing goes on with its gateway when the process dies` |
| RF-SAL-06 | M | GPS fix check for each collar in the checklist before the outing | `OutingChecksTest: a collar that speaks without a position has no GPS fix`<br>`NewOutingTest: a collar without a GPS fix says when it had the last one` |

## Activity

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-EST-01 | M | Metrics per animal and outing: distance, duration, moving time, average speed (total and moving), maximum speed, elevation gain and loss, minimum and maximum altitude, maximum distance from the user | `ActivityStatsTest: a straight line`<br>`ActivityStatsTest: a circle`<br>`ActivityStatsTest: a slope without steps, up and down`<br>`ActivityStatsTest: how far from the user, who was also walking` |
| RF-EST-02 | M | Quality filtering: excessive uncertainty, impossible jumps, jitter with the animal at rest | `ActivityStatsTest: a position 5 km away changes nothing`<br>`ActivityStatsTest: an animal at rest does not walk, however wrong its GPS is` |
| RF-EST-03 | M | Quality indicator and treatment of gaps | `ActivityStatsTest: the quality says how much to trust`<br>`ActivityStatsTest: a long gap adds nothing, and says so`<br>`StyleComposerTest: only the gaps are dashed`<br>`KnownWayTest: the pace of the tracker says what a gap is` |
| RF-EST-04 | M | The user's own track, recorded with the phone's GPS during the outing, with the same metrics | `UserTrackRecorderTest: it stores where the user goes, but only during the outing`<br>`UserTrackRecorderTest: it goes on after the death of the app`<br>`UserTrackTest: withTheScreenOffTheAppStoresWhereTheUserGoes` |
| RF-EST-05 | S | Live statistics during the outing | `LiveActivityTest: it changes with each position of the outing in progress`<br>`ActivityAccumulatorTest: it gives the same as computing everything at once, after each position`<br>`MapViewModelTest: during an outing it says how far each animal has gone` |
| RF-EST-06 | M | Outing detail: map with coloured routes, card per animal, comparison, and altitude and speed charts | `ActivityTimeTest: the routes of ten hours are ready at once`<br>`ActivityTimeTest: ten hours of five animals are computed at once`<br>`OutingsTest: the animals and the user can be compared side by side, and each one leads to its way`<br>`WalkTest: each chart says its key values, and the cursor those of each moment` |
| RF-EST-07 | C | Splits per kilometre | `ActivityRouteTest: each kilometre has its time`<br>`WalkTest: it says how long each kilometre or mile took` |
| RF-EST-08 | M | Activity per animal: list of outings and totals per week, month and year | `PeriodTotalsTest: the totals are the sum of the outings, whatever the period`<br>`AnimalActivityTest: the totals of each week, month and year are there, one after another` |
| RF-EST-09 | S | Records per animal: longest outing, greatest elevation gain, highest maximum speed, greatest distance away | `PeriodTotalsTest: each record is of the first outing that did it`<br>`AnimalActivityTest: each record leads to its outing, and another one takes its place if that is edited or deleted` |
| RF-EST-10 | S | Edit outing: name, notes, trim start and end, exclude an animal | `EditOutingTest: the user changes the words, the time and who counts`<br>`LiveActivityTest: cutting an outing computes it again, and its positions stay`<br>`EditOutingTest: taking away the cut is also a change` |
| RF-EST-11 | C | Summary card that can be shared as an image | `CardTest: the image has the figures of everybody, and the place only if the user wants`<br>`CardTest: the image goes to the file that the user chooses, and from there to other apps` |

## Files and groups

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-EXP-01 | M | Export an outing or an animal to GPX 1.1, GeoJSON and CSV | `TrackExportTest: the GPX of an outing is valid and has a track for each animal`<br>`TrackExportTest: the GeoJSON has a line for each part, and a point where there is no line`<br>`TrackExportTest: the CSV has every position of the animal, also the wrong ones`<br>`ExportTracksTest: an animal goes to a file with everything that is stored about it` |
| RF-EXP-02 | S | Group package by QR code or file, with optional password encryption | `GroupSharingTest: a new phone gets everything, by a code or by a file`<br>`GroupPackageFormatTest: with a password nobody else reads it`<br>`ShareGroupTest: the code is only for the owner of the phone` |
| RF-EXP-03 | M | Backup and restore of the configuration, with or without history | `BackupsTest: another phone ends up as this one`<br>`BackupTest: with a password, another phone ends up as this one` |
| RF-EXP-04 | S | Import a group package with a prior review | `GroupSharingTest: the user sees what is going to be another way`<br>`JoinGroupTest: the user sees what changes, and then has the same animals as the friend` |
| RF-EXP-05 | S | Owner of each collar, conditional restoration and management of the three admin key slots | `TwoPhonesTest: with what whoever set it up said, the collar ends with its own intervals`<br>`TwoPhonesTest: who still searches gets the fast collar again, although the other one has given it back`<br>`SimulatedAdministratorsTest: there is room for three`<br>`RemoteFirmwareTest: a collar takes as many administrators as it can, and keeps its own key` |

## Settings

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-CFG-01 | M | All the parameters of Appendix A editable, with the default value visible and a reset option | `SettingsTest: the schema has the settings of the SDD and no others`<br>`SettingsTest: each setting has the default and range of the SDD`<br>`EntriesTest: each setting is in one place`<br>`PawTraceRulesTest: NoMagicSettings flags numbers in the domain` |
| RF-CFG-02 | M | Units (metric or imperial), coordinate format and time format | `DistancesTest: feet and miles`<br>`CoordinatesTest: each format says the same place`<br>`EntriesTest: every value can be read`<br>`EditSubjectTest: distances are written in the units of the user` |
| RF-CFG-03 | M | Themes: system, light, dark, outdoor high contrast and night | `PaletteTest: every text can be read in every theme`<br>`PaletteTest: the night theme has nothing but dim red`<br>`PawTraceThemeTest: each mode has its own background` |
| RF-CFG-04 | M | App language independent from the system | `LanguageSwitchTest: since version 13 it is Android that changes the language`<br>`LanguageOfScreensTest: the screen starts again in another language`<br>`TranslationsTest: every module has all its texts in every language, with the same gaps to fill in` |
| RF-CFG-05 | S | Advanced mode with an editable protocol profile | `ProtocolProfileTest: an invalid value is reported with its field`<br>`ProtocolTest: a value waits for the next start and can go back`<br>`ProtocolTest: all of it can go back, after asking` |
| RF-CFG-06 | S | Keep the screen on in the map | `MapViewModelTest: the settings of the user are applied`<br>`SettingsTest: a switch is stored at once` |
| RF-CFG-07 | S | Usage profiles (hiking with dogs, livestock, rescue, hunting) that adjust parameters at once | `UsageProfilesTest: undoing a profile leaves the settings exactly as they were`<br>`UsageProfilesTest: a profile decides its settings and leaves the others alone`<br>`UsageTest: a profile shows what it changes, and only then changes it` |

## Simulator

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-SIM-01 | M | Simulated transport that implements the same interface as BLE, TCP and USB | `SimulatedMeshGatewayTest: contract`<br>`MeshtasticGatewayTest: contract` |
| RF-SIM-02 | M | JSON scenarios: number of animals, trajectories, signal losses, battery and replies to commands | `BundledScenariosTest: every scenario loads, and all its nodes send positions`<br>`BundledScenariosTest: the lost dog reappears far away after a long silence, with an old position in the handshake`<br>`ScenarioReaderTest: reads every field of a scenario` |
| RF-SIM-03 | M | Demo mode from the onboarding and the settings, clearly signposted | `DemoTest`<br>`AppScreenTest: the banner is there only in the demo`<br>`WelcomeTest: the demo mode is one touch away`<br>`DemoScenariosTest` |

## Diagnostics

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RF-DIA-01 | S | Log of received and sent packets with filters | `PacketsTest: each packet says who, to whom and how it was heard`<br>`PacketsTest: the user can leave only some of them`<br>`PacketRecorderTest: it keeps as many as the user wants` |
| RF-DIA-02 | S | Exportable log of events and errors | `ReportTest: the user reads the same that goes to the file`<br>`ReportTest: the places are there only after asking for them`<br>`DiagnosticFilesTest: the report has none of the known keys` |
| RF-DIA-03 | C | Assisted range test | `RangeBookTest: it says how far each position was heard, and how well`<br>`RangeTestTest: it says how far the collar was heard, and how well at each distance`<br>`RangeChartsTest: the map starts with the places of who moved` |
| RF-DIA-04 | S | Capture of what the gateway sends, saved in a file that the tests can repeat (§16.1) | `CaptureRecorderTest: the capture is one that the tests can repeat, without secrets`<br>`RedactionTest: no text and no bytes of a node stay, except the ones that say nothing about its owner`<br>`DiagnosticsTest: from the start to the file` |

## Quality of the app

| Requirement | Priority | What it asks | What verifies it |
|---|---|---|---|
| RNF-REL-01 | Quality | Zero loss of received positions | `IngestionStressTest`<br>`IngestionPipelineTest: a failure is retried once`<br>`IngestionPipelineTest: after a failure another copy of the packet can still be stored` |
| RNF-REL-02 | Quality | Recovery after process death during an outing | `ProcessDeathTest: afterTheDeathOfTheProcessTheOutingGoesOnOrTheUserKnows` |
| RNF-REL-03 | Quality | Tolerance to malformed data | `FrameCodecTest: no sequence of bytes breaks it`<br>`PacketMapperTest: no content breaks it`<br>`MalformedPmtilesTest: one hundred thousand wrong files` |
| RNF-REL-04 | Quality | Stability | The beta: reports of the [testers](../.github/ISSUE_TEMPLATE/field-test.yml), because the app sends nothing by itself. |
| RNF-PERF-01 | Quality | Cold start to a visible map, without network | [Performance](testing/performance.md), on a phone. |
| RNF-PERF-02 | Quality | Marker update latency | `MarkerLatencyTest` |
| RNF-PERF-03 | Quality | Map smoothness | [Performance](testing/performance.md), on a phone. |
| RNF-PERF-04 | Quality | Database queries | `LargeHistoryTest`<br>`PawTraceStorageTest: the latest positions are found through the index` |
| RNF-PERF-05 | Quality | Memory | [Performance](testing/performance.md), on a phone. |
| RNF-BAT-01 | Quality | Consumption during an outing | [Hardware checklist](testing/hardware-checklist.md), in an outing of 8 hours. |
| RNF-BAT-02 | Quality | Adaptive phone GPS | `LocationPaceTest: each use has its pace, from the fastest to the slowest`<br>`UserLocatorTest: to save battery, the phone rests while the node knows it` |
| RNF-BAT-03 | Quality | Sensors on demand | `MapViewModelTest: the sensors are off when nobody looks`<br>`NavigateViewModelTest: the compass is on only while the screen is there` |
| RNF-SEC-01 | Quality | Secrets encrypted at rest | `SecretStorageTest: the file does not contain the secret in any form`<br>`SecretStorageTest: the same secret is never encrypted the same way twice` |
| RNF-SEC-02 | Quality | No secret in logs | `DiagnosticFilesTest: the report has none of the known keys`<br>`MaskingLoggerTest: a registered secret is never written, whatever carries it`<br>`SecretTest: a secret does not appear in its text form` |
| RNF-SEC-03 | Quality | Secure downloads | `MapDownloadTest: each refusal has its error`<br>`PmtilesExtractorTest: it takes the same as the official tool`<br>`MapSourceDraftTest: it says all that is missing` |
| RNF-SEC-04 | Quality | Protected group package | `PasswordCipherTest: it only opens with its password and in its place`<br>`GroupPackageFormatTest: with a password nobody else reads it` |
| RNF-SEC-05 | Quality | Minimal surface | `PermissionsTest: the other apps can only open the first screen`<br>`AppAlertIntentsTest: an address that the app has not written leads nowhere` |
| RNF-PRIV-01 | Quality | No tracking | `ArchitectureTest: the project respects every rule`<br>`PermissionsTest` |
| RNF-PRIV-02 | Quality | Local data | `BackupRulesTest: there are no copies in the cloud`<br>`BackupRulesTest: only the settings travel to another phone` |
| RNF-A11Y-01 | Quality | Contrast and screen reader | `PaletteTest: every text can be read in every theme`<br>`ComponentScreenshotTest`<br>`ComponentTest: a row says everything that it shows, at once` |
| RNF-A11Y-02 | Quality | Touch targets | `ComponentTest: the main action is large`<br>`ComponentScreenshotTest` |
| RNF-A11Y-03 | Quality | Enlarged text | `ComponentScreenshotTest`<br>`MarkerScreenshotTest` |
| RNF-A11Y-04 | Quality | No dependence on colour | `TextsTest: every state has its own name`<br>`MarkerScreenshotTest` |
| RNF-I18N-01 | Quality | Externalised text | `PawTraceRulesTest: NoHardcodedText flags literals that the user would see`<br>`TranslationsTest: every module has all its texts in every language, with the same gaps to fill in`<br>`ComponentScreenshotTest` |
| RNF-I18N-02 | Quality | Languages | `TranslationsTest: every module has all its texts in every language, with the same gaps to fill in`<br>`TranslationsTest: only the languages with almost all the texts are published` |
| RNF-MAINT-01 | Quality | Modularity and coverage | `ArchitectureTest: the project respects every rule`<br>`ArchitectureTest: module rules reject what the SDD forbids and accept what it allows` |
| RNF-MAINT-02 | Quality | Static analysis | Not a test: `./gradlew check` runs detekt, Lint and the format, and the workflow `check.yml` requires it. |
| RNF-MAINT-03 | Quality | Documentation | Not a test: the explicit API mode of the modules without Android, and the review of each pull request. |
| RNF-COMP-01 | Quality | Android versions | `LanguageSwitchTest: an old Android finds the texts in the language of the app`<br>`CollarTrackingTest: before Android 14 the types need nothing`<br>`PhoneLocationSourceTest: before Android 12 it uses the GPS` |
| RNF-COMP-02 | Quality | Tested hardware | [Hardware registry](hardware-registry.md), with the candidate to v1.0. |
| RNF-COMP-03 | Quality | No Google services | `ArchitectureTest: the project respects every rule`<br>`PhoneLocationSourceTest: before Android 12 it uses the GPS` |
| RNF-PORT-01 | Quality | Base for iOS | `ArchitectureTest: the project respects every rule`<br>`ArchitectureTest: import rules reject what the SDD forbids and accept what it allows` |
| RNF-LEGAL-01 | Quality | Licenses and trademark | `AssetLegalTextsTest: the list has the libraries and what is not a library`<br>`AssetLegalTextsTest: the app carries its own license`<br>`AboutTest: each work opens its license`<br>`StoreTextsTest: each language says what the app is and what is new` |
| RNF-OBS-01 | Quality | Local log | `DiagnosticFilesTest: the oldest events make room for the others, also in the file`<br>`DiagnosticFilesTest: the events are there the next time that the app starts`<br>`ReportTest: the user reads the same that goes to the file` |
| RNF-UX-01 | Quality | Outdoor reading | [Field test](testing/field-test-1.md), with people in the sun. |
