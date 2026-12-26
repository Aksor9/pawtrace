# PawTrace SDD: an animal locator on top of Meshtastic

Version 1.2 · 23 December 2026 · Oscar

> Software design document (SDD). Section 20 holds the v1.1 design review. **The decisions approved in section 20.8 take precedence over whatever they modify in sections 1 to 19.**
>
> Version 1.2 translates the document to English, adopts the name PawTrace, and corrects sections 9.3 and 9.6 with the findings of [ADR-001](adr/0001-meshtastic-sdk.md). It does not change the scope.

## 1. Executive summary

PawTrace is a free, offline-first Android app that shows, in real time and on a map downloaded beforehand, the position of animals that carry LoRa trackers with Meshtastic firmware. It works without mobile coverage or internet. The app connects to a Meshtastic node of the user (the gateway) over Bluetooth LE, TCP/IP or USB. Nothing is fixed in the code: the number of animals, their names, colours and icons, the devices, the protocol parameters, the alert rules and the map sources are all configurable by the user.

### 1.1 Problem

- Locators that depend on crowd networks (AirTag, SmartTag) or on mobile coverage (GPS collars with a SIM) stop working in the mountains.
- Professional radio systems for dogs cost hundreds of euros and are closed ecosystems.
- Meshtastic solves the radio part with cheap hardware (about €40–50 per tracker), but its official app is a general messaging tool. It has no concept of "animal", no distance or stale-position alerts, no guided search mode and no management of outings.

### 1.2 Goals

| ID | Goal |
| --- | --- |
| O1 | See the last known position of each animal on an offline map, with its age always visible. |
| O2 | Warn proactively when an animal moves away, stops reporting or has a low battery. |
| O3 | Guide the user to a lost animal: distance, bearing, height difference, track, signal strength and position requests on demand. |
| O4 | Work 100 % without network once the maps are ready, cold start in airplane mode included. |
| O5 | Serve any user with compatible Meshtastic hardware, without recompiling: everything is configurable from the app. |
| O6 | Professional quality: reliable connection, zero loss of received data, automated tests, accessibility and internationalisation. |

### 1.3 Success metrics

The values are design targets; they are validated in the field tests of section 16.

| Metric | Target |
| --- | --- |
| Latency from the app receiving a position packet to the marker being updated | < 1 s (p95) |
| Automatic reconnection to the gateway after coming back into range | < 30 s (p95) |
| Positions received by the app that are not persisted | 0 |
| Crash-free sessions | ≥ 99.5 % |
| Phone battery consumption attributable to the app in an 8 h outing with the screen mostly off | ≤ 15 % (to be validated in the field) |
| Initial setup time with the hardware already prepared | < 10 min |
| Test coverage in domain and protocol modules | ≥ 80 % of lines |
| Cold start to a visible map, without network | < 3 s on a mid-range phone |

## 2. Scope, assumptions and design principles

Version 1.0 is a native Android app without its own backend: everything happens on the phone, and the network is used only to download maps and source catalogues.

### 2.1 In scope (v1.0)

- Connection to a Meshtastic gateway over Bluetooth LE, TCP/IP and USB serial, with several saved gateways and automatic reconnection.
- An unlimited number of animals, each with its own profile (name, species, colour, icon, photo, notes) assigned to a tracker node.
- Live map with positions, age, tracks, and your own position and heading.
- Outings (tracking sessions) with history, export to GPX, GeoJSON and CSV, and an activity log per animal in the style of sports apps: routes, distance, speed, elevation gain, totals and records.
- Offline maps: configurable source catalogue, region download from the app itself, file import and a relief layer.
- Alert engine configurable per animal and per outing.
- Guided search: distance, bearing, height difference, track and signal strength.
- Remote actions: request position now, ring the collar and change the broadcast interval (search mode) through PKC remote administration.
- Provisioning wizard to configure collars and gateway from the app.
- Sharing the group configuration (channel and animal profiles) with another companion through a QR code or a file.
- Built-in mesh simulator, for demo mode and for testing without hardware.
- Interface in Spanish and English, ready for more languages; full accessibility.

### 2.2 Out of scope (v1.0)

| Feature | Reason | Horizon |
| --- | --- | --- |
| iOS | Focus on Android; the domain is written in pure Kotlin to make a port to Kotlin Multiplatform easier | v2 |
| Backend, accounts and cloud sync | Contradicts the offline-first and privacy principles | Not planned |
| Meshtastic MQTT gateway | Needs internet; useful for remote tracking from home | v2, optional |
| General Meshtastic chat | Already covered by the official app | Not planned |
| Firmware updates of the nodes | Risk of bricking the hardware; official tools exist | Not planned |
| Trail navigation (routing) | High complexity; guidance by bearing covers the main case | v2 |
| Watch app (Wear OS) | High value but not essential | v2 |

### 2.3 Assumptions

- Trackers and gateway run Meshtastic firmware 2.5 or later, needed for PKC remote administration. The minimum version is configurable and the app warns if a node is below it.
- The trackers have their own GPS and broadcast their position periodically.
- The user downloads the maps with a connection before leaving.
- The phone has Android 8.0 (API 26) or later, Bluetooth LE and GPS.

### 2.4 Constraints

- **License:** the protocol definitions (protobufs) and the official Meshtastic SDK are GPL-3.0, so the app is published under GPL-3.0.
- **Trademark:** "Meshtastic®" is a registered trademark of Meshtastic LLC. The app is unofficial and uses the name only nominatively, to state compatibility.
- **Radio:** the app never allows parameters outside what the region configured in the firmware admits. It warns about the duty cycle limit of the band (for example, EU 868) when aggressive intervals are chosen.
- **Map providers:** each source is downloaded only if its terms allow it (section 12).
- **Bluetooth:** a Meshtastic node accepts a single BLE client at a time. While PawTrace is connected, the official app cannot be.

### 2.5 Design principles

| ID | Principle | Practical consequence |
| --- | --- | --- |
| P1 | Configuration over code | Every variable value lives in configuration, with a documented default (Appendix A). Protocol constants form a protocol profile that can be edited in advanced mode. No number of animals, name, colour or UUID appears in business code. |
| P2 | Offline-first | No feature needed during an outing requires network. The app starts in airplane mode with the map visible. |
| P3 | Never lose data | Every received position is persisted before the interface is notified. |
| P4 | Age always visible | A position is never shown without its age; an old position looks different from a recent one. |
| P5 | Fail safely and visibly | Each error has an understandable message and a suggested action. If a component fails (map, phone GPS), the rest keeps working. |
| P6 | Privacy by default | No analytics, no accounts, no data sent. Data leaves the phone only through an explicit action of the user. |
| P7 | Hexagonal architecture | The domain does not know Android, Bluetooth or MapLibre. Adapters are interchangeable and can be tested separately. |
| P8 | Designed for the outdoors | High contrast, large touch targets, use with gloves and with one hand, night mode and low consumption. |
| P9 | Species and hardware agnostic | The "animal" is generic (dog, horse, sheep...) and the species is configurable. Any Meshtastic node with GPS works as a tracker. |

## 3. Glossary

| Term | Definition |
| --- | --- |
| Animal | Entity followed by the app: it has a profile (name, species, colour, icon, photo) and an assigned tracker. In the code it is called `Subject`, so as not to be limited to animals. |
| Tracker (collar) | Meshtastic node with GPS worn by the animal, for example a SenseCAP T1000-E. It usually has the `TRACKER` role. |
| Gateway | The user's Meshtastic node to which the app connects (over BLE, TCP or USB). It receives the packets of the mesh and delivers them to the phone. |
| Repeater | Optional node placed on a high point to extend coverage. Role `ROUTER` or `REPEATER`. |
| Node | Any Meshtastic device that the app has heard. It is identified by its node number (`nodeNum`, a 32-bit integer) or its text ID (`!a1b2c3d4`). |
| Mesh | LoRa network in which the nodes relay other nodes' packets up to a maximum number of hops (`hop_limit`). |
| Channel | Logical grouping in Meshtastic with a name and an encryption key. Only those who have the key can decrypt the packets of a channel. |
| PSK | Pre-shared key: symmetric key of the channel (AES). It is a secret of the user. |
| PKC | Public Key Cryptography: a public and a private key per node (firmware 2.5+). Used for direct messages and remote administration. |
| Admin key | Public key of a node that is authorised to administer another node remotely. Each node admits up to three. |
| Modulation preset | Predefined combination of LoRa parameters (for example `LONG_FAST`). All the nodes that talk to each other must use the same one. |
| Region | Frequency band and legal limits of the firmware (for example `EU_868`, `US`). |
| Duty cycle | Maximum percentage of time that a node can transmit in the band, set by the regulations of each region. |
| GPS fix | Position computed by the GPS receiver, with its time and quality (satellites, PDOP). |
| Age | Time elapsed since the GPS fix of a position (or since its reception, if the fix has no reliable time). |
| Freshness | State derived from the age: live, delayed, stale or lost (section 11). |
| Outing | Tracking session with a start and an end. It groups positions, alerts and events for the history. |
| Track | Sequence of positions of an animal during an outing, drawn on the map. |
| Offline region | Map area downloaded to the phone, with its source, bounds and zoom range. |
| Map source | Origin of cartographic data (vector, raster or elevation) with its URL, license and download policy. |
| PMTiles | Single-file format for map tiles that MapLibre can read from local storage. |
| Protocol profile | Set of constants of the Meshtastic protocol (UUIDs, sizes, timeouts, serial frames). It has default values and can be edited in advanced mode. |
| Mesh simulator | Built-in fake transport that generates synthetic nodes and positions for demos and tests. |
| Group package | File or QR code that contains the channel configuration and the animal profiles, to share them with another companion. |

## 4. Actors, personas and context of use

The app serves four profiles with different needs. That is why the number of animals, the intervals and the alert rules are configurable, and there is no single rigid flow.

### 4.1 System actors

| Actor | Type | Interaction with the app |
| --- | --- | --- |
| User | Person | Configures, watches the map, receives alerts, looks for animals. |
| Gateway | Hardware | Delivers mesh packets and accepts commands over BLE, TCP or USB. |
| Tracker | Hardware | Broadcasts position and telemetry; accepts remote commands if authorised. |
| Repeater | Hardware | Relays packets; transparent to the app. |
| Other people's nodes | Third-party hardware | They may relay the user's encrypted packets; the app ignores them except for diagnostics. |
| Map provider | External service | Serves files or tiles to download with a connection. |
| Android system | Platform | Grants permissions, manages foreground services, notifications and power saving. |

### 4.2 Personas

**Laura, hiker with two dogs.** She goes to the mountains at weekends, for 4 to 10 hours. Her dogs run free and sometimes chase wildlife. Medium technical knowledge. She wants to see at a glance where they are, and the phone to warn her if they move away. She needs: few steps, reliable alerts and good battery life.

**Andrés, extensive livestock farmer.** He has 25 cows on mountain pastures, each with a tracker. He checks their position once or twice a day. He needs: many animals on the map without cluttering it, long intervals so that the batteries last for weeks, polygon geofences, and alerts when an animal leaves the area.

**Marta, handler in a canine rescue group.** She works with two other handlers in the same operation. She needs: several users seeing the same dogs, short intervals, sharing the group configuration in seconds, and exporting the tracks for the report.

**Pablo, maker and integrator.** He builds his own nodes and tries configurations. He needs: TCP and USB connection, access to advanced protocol parameters, packet diagnostics and exportable logs.

### 4.3 Context of use in the mountains

These conditions are design requirements, not anecdotes:

- **No coverage or internet** for hours.
- **Direct sunlight**, which makes the screen harder to read, and **night**, which demands a dark mode that does not dazzle.
- **Gloves and a single hand**: large touch targets, and critical actions one tap away.
- **Cold**, which reduces the battery of the phone and of the nodes.
- **Phone in the pocket with the screen off** most of the time: alerts must arrive through sound and vibration.
- **Stress** when an animal gets lost: the critical information (last position, age, distance, bearing) must be understood in less than 2 seconds.
- **Terrain**: ridges block the LoRa signal; the app must teach the user to climb to high points and must not give false certainty.

## 5. User journeys

Eight journeys cover the full cycle: preparing the equipment at home, going out, reacting when an animal gets lost, and reviewing afterwards. Each one states its success criterion, which becomes an acceptance test.

| ID | Journey | Main persona | Success criterion |
| --- | --- | --- | --- |
| UJ-01 | First setup | Laura | Live map with her animals in less than 10 min, without reading external documentation |
| UJ-02 | Add and provision a collar | Laura, Andrés | Collar configured and visible on the mesh without using another app |
| UJ-03 | Prepare the map of an area | Everyone | Region downloaded, verified and visible in airplane mode |
| UJ-04 | Mountain outing | Laura, Marta | Continuous tracking for hours with the screen off, and reliable alerts |
| UJ-05 | Lost animal: guided search | Laura, Marta | The user knows in less than 2 s where the animal was, when, and which way to go |
| UJ-06 | Share the group with another companion | Marta | The second phone sees the same animals in less than 2 min |
| UJ-07 | Review the history and export | Marta, Andrés | Track of an outing exported as GPX and opened in another tool |
| UJ-08 | Review each dog's activity | Laura | Distance, speed and elevation gain of each dog in an outing, and its total for the month, in less than 3 taps |

### UJ-01 First setup

Demo mode lets the user try the app without hardware. If the gateway has an incompatible configuration, the app offers to correct it instead of failing silently.

The diagram shows the whole journey, in the order in which the user meets each part. Each permission is asked for when it is needed (§15.1), not in a step of its own: Bluetooth or the local network when the user searches for or connects the gateway, location when the map shows animals, and notifications with the first alert or outing. The user can leave the gateway for later, and goes to the map. The usage profile (RF-CFG-07) comes before the gateway, because the template of the first collar depends on it. The user can leave it for later too.

```mermaid
flowchart TD
    A[First start] --> B[Welcome: what the app does and which hardware it needs]
    B --> C{Try demo mode?}
    C -- Yes --> D[Start mesh simulator] --> Z1[Map with simulated animals]
    C -- No --> P[Say what the app is for: usage profile] --> E[Ask for permissions: Bluetooth, location, notifications]
    E --> F{Permissions granted?}
    F -- No --> F1[Explain what stops working and open settings] --> E
    F -- Yes --> G[Choose transport: BLE, TCP or USB]
    G --> H[Search for nearby gateways]
    H --> I[Choose gateway and enter pairing PIN]
    I --> J[Handshake and download of the node configuration]
    J --> K{Region, firmware and channel valid?}
    K -- No --> K1[Correction wizard with proposed changes] --> J
    K -- Yes --> L[List of nodes heard on the mesh]
    L --> M[Create animals and assign a tracker to each one]
    M --> N[Download map of the usual area]
    N --> Z2[Live map]
```

### UJ-02 Add and provision a collar

If the collar already broadcasts on the mesh, assigning it is enough. If it is new, the app connects directly to it over Bluetooth and applies the tracker template, showing each change first.

```mermaid
flowchart TD
    A[Add collar] --> B{Does the collar already appear on the mesh?}
    B -- Yes --> C[Choose it from the list of unassigned nodes]
    B -- No --> P{Does the gateway have the region, the private channel and the radio of the group?}
    P -- No --> P1[Show the difference and open its setup] --> P
    P -- Yes --> D[Disconnect the gateway temporarily]
    D --> E[Connect to the collar over BLE]
    E --> F[Read its current configuration]
    F --> G[Apply tracker template: role, region, preset, channel, interval, precision, name, gateway admin key, buzzer]
    G --> H[Show differences before writing]
    H --> I{Does the user confirm?}
    I -- No --> X[Cancel without changes] --> R
    I -- Yes --> J[Write configuration in a transaction and reboot the collar]
    J --> R[Reconnect to the gateway]
    R --> K{Does the collar appear, obey and say where it is within the configured time?}
    K -- No --> K1[Guided diagnosis: not heard, does not obey, no GPS fix] --> K
    K -- Yes --> C
    C --> L[Assign to a new or existing animal]
```

### UJ-03 Prepare the map of an area

```mermaid
flowchart TD
    A[Offline maps] --> B[Choose source from the catalogue]
    B --> C{Does the source allow offline download?}
    C -- No --> C1[Show reason and offer another source or a file import]
    C -- Yes --> D[Select area: rectangle, current view or radius around a point]
    D --> E[Choose maximum zoom and extra layers: relief]
    E --> F[Estimate size and check free space and source limits]
    F --> G{Within limits?}
    G -- No --> E
    G -- Yes --> H[Background download, resumable, with progress]
    H --> I[Verify file integrity]
    I --> J[Region available offline]
```

### UJ-04 Mountain outing

1. **Before leaving**, the app shows a checklist: gateway connected, each collar with a valid GPS fix, battery of each collar above the threshold, map of the area downloaded and correct permissions. A red item does not block the outing, but it is explained. A valid GPS fix is a recent position with an uncertainty up to `alert.maxUncertaintyM` (NF-15). If the collar speaks but has none, its GPS does not know where it is, so the app says how old the last valid one is and asks to leave the collar outdoors for a few minutes. If the collar has said nothing lately, it can also be off, and the app says so.
2. **Start outing**: the foreground service starts, the alert rules of the outing apply and the track starts recording.
3. **During the outing**, the user checks the map from time to time. With the screen off, the app keeps receiving positions and evaluating alerts.
4. **End outing**: a summary with the distance covered by each animal, maximum distance away, alerts triggered and an option to export.

### UJ-05 Lost animal: guided search

This is the most critical journey. The app never presents a stale position as if it were current, and it proposes concrete actions at each point.

```mermaid
flowchart TD
    A[Alert: animal far away or no signal] --> B[Animal sheet: last position, age, distance, bearing, height difference]
    B --> C{Recent position?}
    C -- Yes --> D[Navigate mode: arrow, distance and movement track]
    C -- No --> E[Request position now]
    E --> F{Does the collar reply?}
    F -- Yes --> D
    F -- No --> G[Suggestions: climb to a high point, go to the last position, follow the direction of the track]
    G --> H[Turn on remote search mode: short interval]
    H --> E
    D --> I{Less than 100 m or strong signal?}
    I -- No --> D
    I -- Yes --> J[Hot-cold signal meter and ring the collar]
    J --> K{Found?}
    K -- Yes --> L[Mark as found and restore normal interval]
    K -- No --> G
    G -.-> M[Share last position in geographic and UTM coordinates when there is coverage]
```

### UJ-06 Share the group with another companion

1. Marta opens **More > Share and backups > Share the group**, confirms with the lock of the phone, and the app generates a QR code with the group package: channel, key, network mode, preset, animal profiles (name, species, colour, icon, assigned node) and whose each collar is (§9.9). With too many animals for a code, it saves a file. The password is optional in both.
2. A notice says that the QR code contains the channel key and should be shared only in person.
3. The second handler scans the QR code in **More > Share and backups > Join a group**, or opens the file, reviews what is imported and confirms.
4. Their app creates the animal profiles and takes them to write the same channel in their own gateway, where they see each change before it is made.
5. Both see the animals. If the second handler also has to turn on the search, Marta adds their node to those that each collar obeys (§9.9).

### UJ-07 Review the history and export

1. The user chooses a past outing, sees each animal's track and touches **Replay the outing** to see it again over time, as fast as they want.
2. They can filter by animal and by time range.
3. They export to GPX, GeoJSON or CSV through the system file picker, without the app needing storage permissions. From the replay, only the time range that they chose goes to the file.

The replay shows what was known at each moment and nothing else. An animal stays in its last position until the next one, with the age and the freshness that it had then, because a movement between two positions would be invented (P3). The thresholds of the freshness come from how often the collar was heard in that outing (REV-03). The user is on the map only where the phone knew the way. The alerts of then are not repeated.

GPX and GeoJSON have the route as the map draws it: without the positions that cannot be true, and cut where nobody knows the way (§10.6). CSV has every stored position, with its accuracy, its signal and how it was received.

### UJ-08 Review each dog's activity

It works like a sports app, but with a sheet per animal. The figures in this example are illustrative.

1. When an outing ends, the app opens its summary: a map with each dog's route in its colour and Laura's in grey, and a card per dog with distance, moving time, average and maximum speed, elevation gain and maximum distance away.
2. Laura compares at a glance: she walked 9 km; Luna, 21 km; Nala, 17 km.
3. She taps Luna's card and sees her altitude profile, the speed chart along the outing and a data quality indicator.
4. From Luna's sheet, the **Activity** tab shows all her outings, the totals for the week, the month and the year, and her records.
5. If she forgot to end the outing back at the car, she trims the end; the app recomputes all the figures.
6. She exports each dog's route as GPX or shares a summary card as an image.

## 6. Functional requirements

There are 101 requirements in 15 areas. MoSCoW priority: **M** (must be in v1.0), **S** (should be in v1.0), **C** (could be, if there is time). Each acceptance criterion is verifiable and becomes at least one automated or field test. Every numeric value described as "configurable" has its default in Appendix A.

### 6.1 Connection and transports (CON)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-CON-01 | Discover gateways over BLE, filtering by the service UUID of the protocol profile | M | The list shows name, address and RSSI, refreshes every ≤ 2 s, and the scan stops after the configured time |
| RF-CON-02 | Connect over BLE with PIN pairing and MTU negotiation | M | A wrong PIN produces a specific message and allows a retry; the negotiated MTU is logged |
| RF-CON-03 | Connect over TCP to a configurable host and port | S | Connects to a node with Wi-Fi on the same local network, without internet |
| RF-CON-04 | Connect over USB serial with a configurable speed | C | Connects to a node over USB-OTG and requests the system's USB permission |
| RF-CON-05 | Save several gateways, with a default one and automatic connection on opening | M | On opening, the app connects to the default one without interaction |
| RF-CON-06 | Automatic reconnection with configurable exponential backoff (minimum, maximum, jitter) | M | No limit of attempts during an active outing; reconnects in < 30 s (p95) after coming back into range |
| RF-CON-07 | Connection state visible at all times | M | The top bar shows connected, connecting, reconnecting (attempt N), disconnected or error, with an associated action |
| RF-CON-08 | Full handshake with a timeout and validation of the gateway configuration | M | If the region is not set or the firmware is below the minimum, the user is told and the wizard is offered |
| RF-CON-09 | Keep the connection in the background through a foreground service | M | With the screen off for 8 h, every position received by the gateway reaches the database |
| RF-CON-10 | Contextual help for typical failures | S | If the BLE connection is rejected, the app suggests closing other apps connected to the node and restarting Bluetooth |

### 6.2 Mesh nodes (NOD)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-NOD-01 | Database of heard nodes: ID, names, model, role, last heard, SNR, RSSI, hops, battery and last position | M | It is updated with each NodeInfo, Position and Telemetry received, and survives restarts |
| RF-NOD-02 | Node list that can be filtered and sorted | M | Filters: assigned, unassigned, with GPS, heard in the last N minutes |
| RF-NOD-03 | Hide other people's nodes | S | A hidden node does not appear on the map or in lists except in diagnostics |
| RF-NOD-04 | Technical sheet of the node | C | Shows hardware, firmware, role, channel and radio metrics |

### 6.3 Animals (ANI)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-ANI-01 | Create, edit and delete an unlimited number of animals: name, species, colour, icon, photo, notes and identification data | M | Tested with 100 animals without degrading the map; the species comes from an editable catalogue |
| RF-ANI-02 | Assign and reassign a tracker to an animal | M | A node can be assigned to only one active animal; the assignment history is kept |
| RF-ANI-03 | Parameters per animal that inherit from the global ones: expected interval, stale threshold, alert distance, low battery | M | An empty value uses the global one; the interface shows where each value comes from |
| RF-ANI-04 | Groups of animals to filter and apply rules | S | An animal can be in several groups; rules accept a group as target |
| RF-ANI-05 | Archive an animal without deleting its history | S | An archived animal does not appear on the map but does in the history |
| RF-ANI-06 | Accessible colour validation | S | If the chosen colour does not have ≥ 3:1 contrast with the map, the user is warned and a close one is proposed |

### 6.4 Live map (MAP)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-MAP-01 | Marker per animal with its colour, icon, optional name and age | M | The marker updates < 1 s (p95) after the position is received |
| RF-MAP-02 | Marker style according to freshness, not through colour alone | M | Live, delayed, stale and lost also differ in opacity, outline and badge |
| RF-MAP-03 | Position and heading of the user | M | Uses the phone's GPS and compass; works without network |
| RF-MAP-04 | Track of each animal with configurable duration and point simplification | M | 60 fps with 20 animals and 2 h of track on a mid-range phone |
| RF-MAP-05 | Uncertainty circle of the position | M | Computed from the declared precision of the packet or the PDOP; hidden if there is no data |
| RF-MAP-06 | Bottom sheet with the list of animals: distance, bearing, age and battery | M | Sortable by distance, age or name; a tap centres the animal |
| RF-MAP-07 | Camera controls: centre on me, fit all, follow an animal | M | Each control works with a single tap and with a screen reader |
| RF-MAP-08 | Switchable layers: base, relief, tracks, geofences, unassigned nodes | S | The selection persists between sessions |
| RF-MAP-09 | Configurable coordinate format: decimal, degrees-minutes-seconds and UTM | S | Copied coordinates match a reference tool within ≤ 1 m |
| RF-MAP-10 | Measure the distance between two points | S | Geodesic distance with an error < 0.5 % against the reference |
| RF-MAP-11 | User markers: car, meeting point, shelter | C | They are saved, exported and can be used as the centre of a geofence |
| RF-MAP-12 | Map usable without downloaded regions | M | Without a base map, a neutral background with grid and scale is shown, and all the positions |

### 6.5 Offline maps (OFF)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-OFF-01 | JSON source catalogue: bundled with the app, updatable from a configurable URL and extensible by the user | M | An invalid catalogue is rejected with a message and the previous one is kept |
| RF-OFF-02 | Download a region: area selection, maximum zoom, size estimate, and check of space and of the source's policy | M | The estimate is within < 25 % of the final size; the limit declared by the source is never exceeded |
| RF-OFF-03 | Two download strategies depending on the source: PMTiles extraction by HTTP ranges, and tile package | M | Both produce a region visible in airplane mode |
| RF-OFF-04 | Background downloads, resumable, with pause, cancel and retries | M | After losing the network or closing the app, the download continues where it stopped |
| RF-OFF-05 | Import `.pmtiles` files from the system file picker | M | The header and tile type are validated before accepting |
| RF-OFF-06 | Manage regions: list, rename, see size, update and delete | M | The total space used and the free space are shown |
| RF-OFF-07 | Relief layer from a downloadable elevation source | S | The hillshade is rendered offline on top of the base map |
| RF-OFF-08 | Visible attribution of each active source | M | Complies with the license of each source, ODbL for OSM data included |
| RF-OFF-09 | Bundled styles (light, dark, high contrast) with packaged fonts and icons | S | No style makes network requests when rendering |
| RF-OFF-10 | Suggest a download when an outing starts in an area without a map | C | Detected by comparing the user's position with the saved regions |

### 6.6 Alerts (ALR)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-ALR-01 | Rule for maximum distance from the user (virtual leash) per animal or group | M | It triggers once when the threshold is crossed, with hysteresis |
| RF-ALR-02 | Stale position rule: no position for X minutes | M | It is evaluated even if no packets arrive (timer) |
| RF-ALR-03 | Low collar battery rule | M | Uses the device telemetry; configurable threshold |
| RF-ALR-04 | Rule for losing the gateway connection during an outing | M | It triggers after N seconds without a connection |
| RF-ALR-05 | Fixed geofence, circular or polygonal: exit or enter | S | The polygon is drawn on the map or imported as GeoJSON |
| RF-ALR-06 | Sustained abnormal speed | C | Detects chases (for example, > 15 km/h for 60 s) |
| RF-ALR-07 | Notifications with Android channels per severity, configurable sound and vibration | M | Critical ones use a high-priority notification with full screen if the user allows it |
| RF-ALR-08 | Configurable hysteresis and debounce | M | A position that oscillates around the threshold produces no more than one alert per window |
| RF-ALR-09 | Acknowledge and snooze alerts, logged in the outing | M | Each alert stores the time it was triggered, acknowledged and resolved |
| RF-ALR-10 | Repeat critical alerts until they are acknowledged | S | Configurable repetition interval |

### 6.7 Guided search (GUI)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-GUI-01 | Navigation screen: bearing arrow relative to the phone's orientation, distance, height difference and age | M | Readable in 2 s in full sunlight; the arrow freezes and says so if the compass is not calibrated |
| RF-GUI-02 | Movement vector estimated from the track | M | Shows direction and speed only if there are at least 3 recent positions |
| RF-GUI-03 | Signal meter (SNR and RSSI) with trend for the close search | S | Says "getting closer" or "moving away" from the moving average of the last N packets |
| RF-GUI-04 | Contextual search suggestions | S | Example: with no signal for 5 min, it suggests climbing to a high point |
| RF-GUI-05 | Share the last position as text | S | Includes name, time, coordinates in decimal and UTM, and a `geo:` link |

### 6.8 Remote actions (ACT)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-ACT-01 | Request position now | M | Shows sent, acknowledged, answered, or no reply after the timeout |
| RF-ACT-02 | Ring the collar | S | Activates the tracker's external notification; works if the tracker has a buzzer and the module is enabled |
| RF-ACT-03 | Remote search mode: change the collar's position interval through PKC administration, with automatic restoration | S | On marking "found" or after the maximum time, the original interval is restored |
| RF-ACT-04 | Transmission budget | M | The app limits its transmissions per minute (configurable) and explains why when it blocks one |
| RF-ACT-05 | Turn search mode on and off with one tap, per animal or for all, with a visible timer | M | Button in the sheet, on the navigate screen and in the alert notification; shows the active interval, the remaining time and whether the collar has confirmed the change |
| RF-ACT-06 | Automatic activation of search mode on a critical alert | S | Configurable: never, ask (default) or always |
| RF-ACT-07 | Outing mode: intermediate interval during outings to improve the statistics, restored at the end | S | Off by default; before turning it on, the app shows the estimated impact on collar battery and airtime |

### 6.9 Node provisioning (PRV)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-PRV-01 | Editable configuration templates: tracker, gateway and repeater | S | Each template defines only the fields it changes; the rest are respected |
| RF-PRV-02 | Apply a template to a connected node, with a diff view and a transactional write | S | If the write fails half-way, the user is told and can retry without leaving the node inconsistent |
| RF-PRV-03 | Register the gateway's public key as an admin key of the collar | S | After provisioning, a test remote administration request succeeds |
| RF-PRV-04 | Generate a private channel with a random 256-bit key | S | The key is generated with a cryptographically secure generator and is never written to the logs |
| RF-PRV-05 | Validate compatibility between gateway and trackers: region, preset and channel, and that the channel is private (§9.8) | M | If they do not match, the affected node and the exact difference are pointed out |

### 6.10 Outings and history (SAL)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-SAL-01 | Start and end outings, with a prior checklist | M | The checklist reflects the real state of connection, freshness, battery, map and permissions |
| RF-SAL-02 | Persist every received position, with or without an outing, with configurable retention | M | Zero positions lost in the stress test of 10,000 packets |
| RF-SAL-03 | Outing summary | M | Distance per animal, maximum distance away, duration and alerts |
| RF-SAL-04 | Replay of the history over time | S | Time bar with adjustable speed |
| RF-SAL-05 | Recovery after a crash | M | If the app dies during an outing, on reopening it the outing is still active and the service is restored |

### 6.11 Export and share (EXP)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-EXP-01 | Export an outing or an animal to GPX 1.1, GeoJSON and CSV | M | The files validate against their schemas and open in reference tools |
| RF-EXP-02 | Group package by QR code or file, with optional password encryption | S | The user is warned that it contains the channel key |
| RF-EXP-03 | Backup and restore of the configuration, with or without history | M | A restore on another phone reproduces animals, gateways, rules and sources |
| RF-EXP-04 | Import a group package with a prior review | S | The user sees what is created or overwritten before confirming |

### 6.12 Configuration (CFG)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-CFG-01 | All the parameters of Appendix A editable, with the default value visible and a reset option | M | No parameter of Appendix A is fixed in the code |
| RF-CFG-02 | Units (metric or imperial), coordinate format and time format | M | They apply across the app, text notifications and exports included |
| RF-CFG-03 | Themes: system, light, dark, outdoor high contrast and night | M | The night theme does not exceed the configured luminance |
| RF-CFG-04 | App language independent from the system | M | Spanish and English complete; adding a language only requires translating resources |
| RF-CFG-05 | Advanced mode with an editable protocol profile | S | Each value is validated (UUID format, ranges) and can be reset |
| RF-CFG-06 | Keep the screen on in the map | S | Option off by default |

### 6.13 Simulator (SIM)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-SIM-01 | Simulated transport that implements the same interface as BLE, TCP and USB | M | All the integration tests pass with it, without hardware |
| RF-SIM-02 | JSON scenarios: number of animals, trajectories, signal losses, battery and replies to commands | M | Includes standard scenarios: walk, lost animal, draining battery and 100 animals |
| RF-SIM-03 | Demo mode from the onboarding and the settings, clearly signposted | M | A visible banner says "Simulated data" on every screen |

### 6.14 Diagnostics (DIA)

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-DIA-01 | Log of received and sent packets with filters | S | Shows port, source, destination, size, SNR and RSSI |
| RF-DIA-02 | Exportable log of events and errors | S | Keys are masked by default; coordinates are included only if the user chooses so |
| RF-DIA-03 | Assisted range test | C | Records SNR and RSSI against distance and draws them on the map (§10.7) |
| RF-DIA-04 | Capture of what the gateway sends, saved in a file that the tests can repeat (§16.1) | S | The file has no keys, names, texts or coordinates. Only the fields that are known to be safe are written |

### 6.15 Activity and statistics (EST)

Each outing generates an activity record per animal, with the metrics of a sports app. The metrics are computed only from the positions received by radio, so the app always shows their quality and never presents an estimate as an exact measurement (algorithm in section 10.6).

| ID | Requirement | Prio | Acceptance criterion |
| --- | --- | --- | --- |
| RF-EST-01 | Metrics per animal and outing: distance, duration, moving time, average speed (total and moving), maximum speed, elevation gain and loss, minimum and maximum altitude, maximum distance from the user | M | With synthetic reference trajectories, error < 2 % in distance and < 5 % in elevation against the theoretical value |
| RF-EST-02 | Quality filtering: excessive uncertainty, impossible jumps, jitter with the animal at rest | M | A wrong position 5 km away does not alter the distance; an animal at rest for 30 min accumulates no distance |
| RF-EST-03 | Quality indicator and treatment of gaps | M | Each metric shows the median sampling interval and the percentage of time covered; gaps are drawn dashed and do not add distance |
| RF-EST-04 | The user's own track, recorded with the phone's GPS during the outing, with the same metrics | M | Works with the screen off inside the foreground service |
| RF-EST-05 | Live statistics during the outing | S | The map sheet shows the distance covered and current distance away of each animal, updated with each position |
| RF-EST-06 | Outing detail: map with coloured routes, card per animal, comparison, and altitude and speed charts | M | Opens a 10 h outing with 5 animals in < 1 s |
| RF-EST-07 | Splits per kilometre | C | Table of times per kilometre for each animal |
| RF-EST-08 | Activity per animal: list of outings and totals per week, month and year | M | The totals match the sum of its outings |
| RF-EST-09 | Records per animal: longest outing, greatest elevation gain, highest maximum speed, greatest distance away | S | A record is recomputed if the outing that held it is edited or deleted |
| RF-EST-10 | Edit outing: name, notes, trim start and end, exclude an animal | S | Every edit recomputes the metrics and the affected records |
| RF-EST-11 | Summary card that can be shared as an image | C | Image with map and figures, without exact coordinates if the user chooses so |

## 7. Non-functional requirements

The non-functional requirements set the "professional" level: measurable reliability, bounded consumption, accessibility and maintainability. Performance figures are measured on a mid-range reference phone (4 GB of RAM, Android 12 or later).

| ID | Category | Requirement | Measure or verification |
| --- | --- | --- | --- |
| RNF-REL-01 | Reliability | Zero loss of received positions | Persisted in a transaction before being emitted to the interface; stress test of 10,000 packets |
| RNF-REL-02 | Reliability | Recovery after process death during an outing | The service is restored and resumes in < 10 s |
| RNF-REL-03 | Reliability | Tolerance to malformed data | Fuzzing of the decoder with 100,000 random inputs without uncontrolled exceptions |
| RNF-REL-04 | Reliability | Stability | ≥ 99.5 % crash-free sessions in the beta |
| RNF-PERF-01 | Performance | Cold start to a visible map, without network | < 3 s |
| RNF-PERF-02 | Performance | Marker update latency | < 1 s (p95) from reception |
| RNF-PERF-03 | Performance | Map smoothness | 60 fps target; never < 30 fps with 100 animals and active tracks |
| RNF-PERF-04 | Performance | Database queries | < 50 ms for the map queries with 1 million stored positions |
| RNF-PERF-05 | Performance | Memory | < 300 MB in typical use |
| RNF-BAT-01 | Battery | Consumption during an outing | ≤ 15 % in 8 h with the screen mostly off (to be validated in the field) |
| RNF-BAT-02 | Battery | Adaptive phone GPS | Fast pace only when navigating; slower with the map on screen, and the slowest with the screen off (ADR-007) |
| RNF-BAT-03 | Battery | Sensors on demand | The compass runs only with the map or the navigation on screen; no permanent wakelocks |
| RNF-SEC-01 | Security | Secrets encrypted at rest | Channel keys and passwords encrypted with a key kept in the Android Keystore |
| RNF-SEC-02 | Security | No secret in logs | Automated test that looks for known keys in the exported logs |
| RNF-SEC-03 | Security | Secure downloads | HTTPS only for remote sources; hash verification if the source publishes it |
| RNF-SEC-04 | Security | Protected group package | Optional password encryption (AES-GCM and a key derived with a slow KDF) |
| RNF-SEC-05 | Security | Minimal surface | Only the essential Android components are exported; external intents are validated |
| RNF-PRIV-01 | Privacy | No tracking | No analytics or third-party SDKs that send data; no dependency on Google Play Services |
| RNF-PRIV-02 | Privacy | Local data | Positions stay in internal storage; Android cloud backups exclude secrets and, by default, the history |
| RNF-A11Y-01 | Accessibility | Contrast and screen reader | WCAG 2.2 AA; all controls labelled for TalkBack |
| RNF-A11Y-02 | Accessibility | Touch targets | ≥ 48 dp in general and ≥ 56 dp for critical actions, suitable for gloves |
| RNF-A11Y-03 | Accessibility | Enlarged text | Works with the system font at 200 % |
| RNF-A11Y-04 | Accessibility | No dependence on colour | Every state has an additional cue: shape, icon, text or pattern |
| RNF-I18N-01 | Internationalisation | Externalised text | Zero visible text in the code; plurals and local formats; ready for right-to-left scripts |
| RNF-I18N-02 | Internationalisation | Languages | Spanish and English at 100 %; pseudolocalisation in the tests |
| RNF-MAINT-01 | Maintainability | Modularity and coverage | Domain without Android dependencies; coverage ≥ 80 % in domain and protocol, ≥ 60 % overall |
| RNF-MAINT-02 | Maintainability | Static analysis | Detekt, Android Lint and format without errors in continuous integration |
| RNF-MAINT-03 | Maintainability | Documentation | KDoc on the public API of the core modules; each relevant decision in an ADR |
| RNF-COMP-01 | Compatibility | Android versions | From Android 8.0 (API 26); `targetSdk` as required by Google Play on the release date |
| RNF-COMP-02 | Compatibility | Tested hardware | SenseCAP T1000-E, LilyGO T-Beam Supreme, Heltec V3 and RAK4631 with firmware ≥ 2.5 |
| RNF-COMP-03 | Compatibility | No Google services | Works fully on an Android without Google Play Services |
| RNF-PORT-01 | Portability | Base for iOS | Domain and protocol in pure Kotlin (JVM), without Android APIs |
| RNF-LEGAL-01 | Legal | Licenses and trademark | GPL-3.0; third-party licenses screen; map attribution; unofficial trademark notice |
| RNF-OBS-01 | Observability | Local log | Structured logs with levels in a local ring buffer, exportable by the user |
| RNF-UX-01 | Usability | Outdoor reading | The critical information of an animal is understood in 2 s in the test with users in full sunlight |

## 8. Architecture

The app follows a hexagonal architecture in Gradle modules. The domain is pure Kotlin and defines ports (interfaces); the adapters (Meshtastic, Room, MapLibre, phone GPS, notifications) implement them. The interface uses Jetpack Compose with unidirectional data flow. A single foreground service owns the connection to the mesh, and the database is the source of truth: everything the interface shows comes from it.

### 8.1 Layer view

```mermaid
flowchart TB
    subgraph UI["Presentation (Android)"]
        S["Compose screens"] --> VM["ViewModels: state, events, effects"]
    end
    subgraph DOM["Domain (pure Kotlin)"]
        UC["Use cases"]
        RULES["Rules: freshness, alerts, geodesy"]
        PORTS["Ports: MeshGateway, Repositories, LocationSource, MapStore, Notifier, Clock"]
    end
    subgraph ADP["Adapters (Android / JVM)"]
        MESH["Mesh: Meshtastic SDK behind an adapter, simulator"]
        DB["Room + DataStore + Keystore"]
        MAP["MapLibre + download engine"]
        LOC["Phone GPS and compass"]
        NOTI["Notifications and foreground service"]
    end
    VM --> UC
    UC --> RULES
    UC --> PORTS
    MESH -. implements .-> PORTS
    DB -. implements .-> PORTS
    MAP -. implements .-> PORTS
    LOC -. implements .-> PORTS
    NOTI -. implements .-> PORTS
```

Dependency rule: code arrows always point towards the domain. The domain imports nothing from Android, the Meshtastic SDK or MapLibre.

### 8.2 Gradle modules

| Module | Responsibility | Type |
| --- | --- | --- |
| `:app` | `Application`, single activity, navigation, dependency injection, service declaration | Android app |
| `:build-logic` | Gradle convention plugins (Android, Compose, Kotlin JVM, tests, quality) | Gradle |
| `:core:common` | `AppResult`, `AppError`, `Clock`, dispatchers, logging interface | Kotlin JVM |
| `:core:model` | Domain entities and value objects | Kotlin JVM |
| `:core:geo` | Distance, bearing, UTM, point in polygon, track simplification | Kotlin JVM |
| `:core:domain` | Use cases, ports, freshness rules and alert engine | Kotlin JVM |
| `:core:mesh` | Mesh adapter: transports, protocol profile, mapping of packets to domain events | Android library |
| `:core:mesh-simulator` | Simulated gateway and scenario engine | Kotlin JVM |
| `:core:database` | Room: entities, DAOs, migrations | Android library |
| `:core:datastore` | Settings (DataStore), secrets (Keystore), and the protocol profile, the event log and the last failure (files) | Android library |
| `:core:maps` | Source catalogue, download engines, region storage, style generator | Android library |
| `:core:location` | Adapters for the phone's GPS and compass | Android library |
| `:core:notifications` | Notification channels and presentation of alerts | Android library |
| `:core:designsystem` | Theme, typography, colours, base components, icons | Android library |
| `:core:map-ui` | Compose map component and layers for animals, tracks and geofences | Android library |
| `:core:testing` | Fakes of the ports, test rules, sample data | Kotlin JVM + Android |
| `:e2e` | Tests that kill, update or restart the app from outside, in an emulator | Android test |
| `:feature:onboarding` | Welcome, permissions, demo mode | Android library |
| `:feature:gateways` | Find, pair and manage gateways | Android library |
| `:feature:map` | Live map and animal sheet | Android library |
| `:feature:subjects` | Creation and editing of animals, groups and node assignment | Android library |
| `:feature:navigate` | Guided search and remote actions | Android library |
| `:feature:outings` | Outings, checklist, history and replay | Android library |
| `:feature:offlinemaps` | Catalogue, download, import and management of regions | Android library |
| `:feature:alerts` | Rules, log and acknowledgement of alerts | Android library |
| `:feature:provisioning` | Templates and wizard for node configuration | Android library |
| `:feature:share` | Group package, QR, backup, exports | Android library |
| `:feature:settings` | Preferences, advanced mode, licenses, about | Android library |
| `:feature:diagnostics` | Packet and event log, support report, capture | Android library |

```mermaid
flowchart LR
    app[":app"] --> features[":feature:* (12)"]
    app --> adapters["Core adapters: mesh, database, datastore, maps, location, notifications"]
    features --> domain[":core:domain"]
    features --> ui[":core:designsystem + :core:map-ui"]
    adapters --> domain
    domain --> model[":core:model"]
    domain --> geo[":core:geo"]
    domain --> common[":core:common"]
    sim[":core:mesh-simulator"] --> domain
    app --> sim
```

Rules: a `feature` module never depends on another `feature`; navigation between them is resolved in `:app` with typed routes. Only `:app` knows the adapters, and it injects them. `:core:notifications` also uses `:core:designsystem`, so that an alert says the same in a notification and on screen.

### 8.3 Runtime components

```mermaid
flowchart LR
    subgraph SVC["MeshForegroundService"]
        CM["ConnectionManager: state machine"] --> TR["Transport: BLE, TCP, USB or simulated"]
        TR --> DEC["Decoder and deduplicator"]
        DEC --> RT["PacketRouter by port"]
        RT --> POS["PositionHandler"]
        RT --> NI["NodeInfoHandler"]
        RT --> TEL["TelemetryHandler"]
        RT --> RTG["RoutingHandler: ACKs and errors"]
        AE["AlertEngine"]
        TICK["Freshness timer"] --> AE
    end
    POS --> DB[("Room")]
    NI --> DB
    TEL --> DB
    RTG --> CMD["CommandTracker"]
    DB --> AE
    LOCS["User position"] --> AE
    AE --> DB
    AE --> NOT["Notifier"]
    DB --> VMS["ViewModels"]
    VMS --> UIS["Screens"]
    UIS --> CMDS["User commands"] --> CM
```

The service lives while there is an active outing, while a collar still has to go back to its own interval (§9.8), or if the user asks to keep the connection. Otherwise, the connection is kept only with the app in the foreground, to save battery (configurable).

The service does not do the work: it keeps the process alive while `CollarTracking`, in `:app`, keeps the connection. If the process dies in the middle of an outing:

1. Android starts the service again (`START_STICKY`). After an update of the app or a restart of the phone, the app does it when it receives `MY_PACKAGE_REPLACED` or `BOOT_COMPLETED` (provisional, ADR-011).
2. The app connects to the gateway that the outing was using, or to the default one if there was none, and writes in `OUTING_GAP` what was lost: from the death of the process, or from the last thing that arrived if that is later, until the connection is ready again.
3. If Android does not allow the service, the app does not go on in silence: it disconnects and shows the notification "Tap to resume tracking" (REV-19).

What each version of Android allows is in `docs/testing/android-background.md`.

### 8.4 Technology stack

The exact versions are pinned in the version catalogue (`gradle/libs.versions.toml`) when the project starts, always the latest compatible stable one.

| Area | Choice | Reason |
| --- | --- | --- |
| Language | Kotlin 2.x, coroutines and Flow | Android standard; base for Kotlin Multiplatform |
| Interface | Jetpack Compose with Material 3 | Declarative, accessible, dynamic themes |
| Navigation | Navigation Compose with typed routes (kotlinx.serialization) | Type safety between modules |
| Dependency injection | Hilt with KSP | Integration with ViewModel, WorkManager and services |
| Persistence | Room (with WAL) and DataStore | Reactive queries, tested migrations |
| Secrets | Android Keystore with AES-GCM encryption | Keys that cannot be extracted from the device |
| Mesh | Official SDK `org.meshtastic:sdk-*` (GPL-3.0) behind our own adapter; alternative: official protobufs with Wire and our own transport | See ADR-001 in section 18 |
| Map | MapLibre Native Android 11.7 or later | Free, vector, reads local PMTiles with `pmtiles://file://` |
| Downloads | WorkManager + OkHttp | Resumable, with network and battery constraints |
| Serialization | kotlinx.serialization (JSON) | Catalogues, scenarios, backups, group package |
| Dates | kotlinx-datetime | Domain without Android APIs |
| QR | ZXing (generation) and CameraX with ZXing (reading) | No dependencies on Google Play Services |
| Images | The decoder of Android and `androidx.exifinterface` | The photos are few, small and local, so an image library is not needed; Exif says how the camera was held |
| Tests | JUnit 5 (JVM modules), JUnit 4 + Robolectric, Compose UI Test, Turbine, MockK, Roborazzi (screenshots) | Full pyramid without hardware |
| Quality | Detekt, Android Lint, Spotless with ktlint, Kover (coverage) | They block continuous integration if they fail |

### 8.5 Code conventions

- **Unidirectional flow:** each screen exposes an immutable `UiState`, receives `UiEvent` and emits one-shot `UiEffect` (navigation, messages).
- **Errors as values:** use cases return `AppResult<T>`; `AppError` is a sealed hierarchy with a stable code, a localizable message and a suggested action. Exceptions do not cross layers.
- **Injected time:** every calculation that depends on time uses the `Clock` port, so that it can be tested.
- **Typed identifiers:** `SubjectId`, `NodeNum`, `OutingId` are value classes; never loose integers.
- **No magic values:** parameters come from `SettingsRepository` or from the protocol profile; text, from resources.

## 9. Integration with Meshtastic

All access to the mesh goes through a single domain port, `MeshGateway`. Its implementation uses the official Meshtastic protocol models and our own transports, parameterised by a protocol profile, so that no UUID, frame size or timeout is fixed in the code. The decision to rely on the official SDK is in ADR-001 (section 18).

The protocol with the device is simple: a stream of `ToRadio` messages (from phone to node) and `FromRadio` messages (from node to phone), with all the variety of content in Protocol Buffers ([Meshtastic client API](https://meshtastic.org/docs/development/device/client-api/)).

### 9.1 Domain port

```kotlin
interface MeshGateway {
    val connectionState: StateFlow<ConnectionState>
    val events: Flow<MeshEvent> // PositionReceived, NodeUpdated, TelemetryReceived, CommandResult, ...

    suspend fun connect(target: GatewayTarget, profile: ProtocolProfile): AppResult<GatewayInfo>
    suspend fun disconnect()

    suspend fun requestPosition(node: NodeNum): AppResult<CommandHandle>
    suspend fun sendText(node: NodeNum, text: String): AppResult<CommandHandle>
    suspend fun readIntervals(node: NodeNum): AppResult<CommandHandle>
    suspend fun changeIntervals(node: NodeNum, intervals: TrackerIntervals): AppResult<CommandHandle>
    suspend fun readLocalConfig(): AppResult<NodeConfiguration>
    suspend fun writeConfig(target: AdminTarget, changes: ConfigChangeSet): AppResult<Unit>
}

sealed interface GatewayTarget {
    data class Ble(val address: String) : GatewayTarget
    data class Tcp(val host: String, val port: Int) : GatewayTarget
    data class Usb(val deviceId: String, val baudRate: Int) : GatewayTarget
    data class Simulated(val scenarioId: String) : GatewayTarget
}
```

The domain only sees `MeshEvent` and `NodeConfiguration`, which are our own types. The generated protocol types never leave `:core:mesh`.

### 9.2 Transports

| Transport | How it works | Profile parameters |
| --- | --- | --- |
| Bluetooth LE | A GATT service with three characteristics: `ToRadio` (write), `FromRadio` (read) and `FromNum` (notification of new data). MTU 512 is negotiated; on each notification `FromRadio` is read in a loop until an empty value arrives | Service and characteristic UUIDs, MTU, timeout of each GATT operation |
| TCP/IP | Socket with frames: 2 start bytes, 2 length bytes and the protobuf | Port, start bytes, maximum frame size, timeout |
| USB serial | Same frame format as TCP; periodic heartbeat to keep the session alive | Speed, heartbeat interval |
| Simulated | Implements the same interface and generates events from a JSON scenario | Scenario, time speed factor |

Rules of the BLE transport, because of the peculiarities of Android:

- One GATT operation at a time, with a serialized queue and a timeout per operation.
- Explicit handling of generic stack errors (for example, status 133): close the GATT, wait and retry with exponential backoff.
- Pairing (bonding) managed by the app, with clear messages if the PIN is wrong or the system keeps an old pairing.

### 9.3 Handshake

The SDK engine runs a staged handshake with the two fixed nonces that the firmware reserves for it: 69420 asks only for the configuration and 69421 only for the node database (ADR-001).

```mermaid
sequenceDiagram
    autonumber
    participant App as PawTrace
    participant GW as Gateway
    App->>GW: Connect (BLE, TCP or USB) and pair if needed
    App->>GW: Negotiate MTU and enable FromNum notifications (BLE only)
    App->>GW: ToRadio.want_config_id = 69420 (configuration)
    loop Until config_complete_id == 69420
        GW-->>App: FromRadio: my_info, metadata, config, module_config, channel
    end
    App->>GW: ToRadio.want_config_id = 69421 (node database)
    loop Until config_complete_id == 69421
        GW-->>App: FromRadio: node_info x N
    end
    App->>App: Validate region, minimum firmware and channels
    App->>App: Write the node database to Room in a transaction
    App-->>App: State = Ready
    loop Normal operation
        GW-->>App: FromNum notification
        App->>GW: Read FromRadio in a loop until empty
    end
```

Because the nonces are fixed, they do not identify an attempt. The transport discards any pending data when it opens a new connection, so that replies of an earlier incomplete handshake are not mixed in. If a stage does not complete within its timeout (section 9.6), the connection goes to error and is retried.

### 9.4 Reception and decoding

| Received content | Port | Treatment |
| --- | --- | --- |
| `my_info`, `metadata` | n/a | Identity and firmware of the gateway |
| `node_info` | n/a | Creation or update of nodes; includes the last position known by the gateway |
| `config`, `module_config`, `channel` | n/a | Gateway configuration, to validate compatibility and for provisioning |
| `packet` with `POSITION_APP` | 3 | Position: validate, normalise and persist |
| `packet` with `NODEINFO_APP` | 4 | Long name, short name, hardware, role and public key |
| `packet` with `TELEMETRY_APP` | 67 | Battery, voltage and channel utilisation |
| `packet` with `ROUTING_APP` | 5 | Acknowledgements and errors of the commands sent |
| `packet` with `ADMIN_APP` | 6 | Remote administration responses (session key included) |
| `packet` with `TEXT_MESSAGE_APP` | 1 | Diagnostics only |
| `queueStatus` | n/a | Free slots in the gateway's transmit queue, for the command scheduler |
| Encrypted packets of other channels or other ports | n/a | Counted in diagnostics and discarded |

Normalisation of positions:

1. **Coordinates:** `latitude_i` and `longitude_i` are integers in units of 1e-7 degrees. (0, 0) and out-of-range values are discarded.
2. **Time:** the time of the GPS fix in the packet is used (`timestamp`, which needs the position flag TIMESTAMP, or else `time`, that of the clock of the node). If it is missing, or differs from the reception time by more than the configured tolerance, the reception time is used and the position is marked as "approximate time". The reception time is that of the gateway, because it keeps the last packets while the phone is out of reach; if the gateway has no clock, it is that of the app.
3. **Precision:** the precision bits field determines the uncertainty radius; the PDOP and the number of satellites are stored as quality.
4. **Deduplication:** by the pair (source, packet ID) within a configurable window, because the same packet can arrive through several paths of the mesh.
5. **Radio metadata:** SNR, RSSI, hops travelled and reception time are stored; they feed the signal meter.
6. **Channel of the group (REV-16):** a position of a collar that arrives in another channel is not of the group, and it is stored without its animal. The filter works from when the gateway has the channel of the group: until then, the collars still talk in the previous one.
7. **Persistence first:** the position is written to Room before it is emitted; the interface receives it from the reactive query.
8. **Node database (REV-04):** its positions keep their own time and are discarded if they have none or it is in the future. They belong to the animal that wore the collar at that time, and one at the same coordinates as the last stored position of the node is a repetition. Firmware 2.8 also repeats the last packets of each node after the handshake, as if they had just arrived by radio. They are recognised because they come from the LoRa radio without a signal strength, and are treated in the same way.

### 9.5 Sending commands

| Command | Implementation | Requirements |
| --- | --- | --- |
| Request position now | Packet to the node with port `POSITION_APP` and `want_response`; tracked by its packet ID | None in particular |
| Ring the collar | Direct text message with the bell character; the collar has the bell alert with buzzer enabled in its external notification module | Collar with a buzzer and the module configured (the provisioning template does it) |
| Remote search mode | `AdminMessage`: first the position configuration is read to obtain the session key; then the new intervals are written with that key. The second packet confirms them | Firmware 2.5+ and the gateway's public key registered as an admin key of the collar ([remote administration](https://meshtastic.org/docs/configuration/remote-admin/)) |
| Local configuration | `AdminMessage` to the connected node itself, inside an edit transaction that is committed at the end | Direct connection with the node |

**Templates.** What the app writes in a node comes from a template (RF-PRV-01): one for the collars, one for the node of the user and one for the repeaters. Its values are settings (`tpl.*`), and so is which fields it writes: the node keeps the rest.

- **The model decides what can be asked for.** Without a buzzer in the hardware registry, the template leaves the bell as it is. A model that the registry does not know gets all the position flags, because they only add what its GPS knows.
- **First the changes, then the write.** The app reads the node and shows what each field is now and what it will be. What the node already has is not in the list.
- **The template is written whole**, also what does not change. A new role makes the firmware change other values by itself, and if the write fails half-way nobody knows what the node has kept: firmware 2.8 and later saves what arrived after a minute, and earlier versions keep it without saving. Writing it whole again always ends well.
- **The channel of the group goes with every template.** The phone keeps one private channel (RF-PRV-04), and each node that the app sets up gets it as its main channel, with the whole position in it (`tpl.tracker.positionPrecisionBits`) and none in the others. A new node of the factory sends only an approximate place in the public channel. The app makes the channel, or takes the one that a node already has, for those who come from another app. The rest of the channels of the node stay as they are.
- **It is checked afterwards.** The node restarts to use the changes. When the app is connected again, it reads the node and says what it has not kept. This happens for real: in a public channel, the firmware makes the interval longer (§9.8).
- **A node without a region** is silent, because its firmware does not know which rules to follow. The app asks for it, as only the user knows where the node is going to be. A collar takes the one of the gateway.
- **The node of the user** sends its position every 90 seconds, because an older one than `alert.userPositionMaxAgeSec` can not replace that of the phone. The factory setting is 15 minutes, or one hour in the recent firmware.
- **The repeaters** have the role `ROUTER_LATE`: they always repeat, but after the others. The [documentation of Meshtastic](https://meshtastic.org/docs/configuration/radio/device/) keeps `ROUTER` for the best places, and there the ESP32 turns off its Bluetooth.

**A new collar.** The app goes from the gateway to the collar and comes back (UJ-02):

- **First the gateway.** It has to have the region, the private channel and the radio of the network mode (RF-PRV-05). If something is different, the app says what, and does not start. It does not start during an outing either, because nobody would listen to the animals.
- **The collar gets** the tracker template, the region of the gateway, the radio of the network mode, the private channel, a name and the key of the gateway as one of its administrators (RF-PRV-03). Those that it already had stay. If it has no room for another one, the app says it.
- **Each one gets the contact of the other** (`add_contact`), so that they can talk at once and not after the ten minutes that they need to introduce themselves.
- **The app checks it from the gateway**, with what arrives after the visit: whether the collar is heard, whether it answers an order that only an administrator can give, and whether it knows where it is. After `prv.checkTimeoutSec` it says what to look at, and the user can look again.

All commands go through a `CommandScheduler`:

- **Token bucket:** a maximum number of transmissions per minute (configurable) to respect the duty cycle and not saturate the shared channel.
- **Priorities:** requesting a position in search mode has priority over configuration tasks.
- **Device queue:** nothing is sent if the gateway reports that its queue is full.
- **Tracking:** each command has an observable state (queued, sent, acknowledged, answered, failed or expired) with a configurable timeout.

Details of the scheduler:

- **Each token comes back one minute after its use**, so there are never more than `cmd.maxPerMinute` transmissions in any minute, not even after closing and opening the app.
- **A command is stored as sent just before it leaves.** If the app dies in between, it is not sent twice.
- **Asking twice does not send twice.** While a command has not finished, another one of the same type for the same collar is the same command, with the highest of both priorities.
- **The reason is part of the state.** A command in the queue says if it waits for the gateway, for room in its queue or for the budget, and until when.
- **The queue of the gateway** is the `queueStatus` of the protocol. The firmware reports it after each packet and when there is room again. If that report is lost, the app tries again after `cmd.timeoutSec`.
- **Changing the pace of a collar, its administrators or its Bluetooth uses two transmissions** of the budget, because it reads before it writes. Only reading uses one.
- **The app writes its own packet to read a collar.** That of the SDK (0.9.3) asks for no confirmation, and the firmware gives those packets no hops: only the neighbours of the gateway would hear them, and nobody would repeat a lost one.
- **Ringing ends with the acknowledgement**, because the collar does not answer anything else.
- **Some models rest after an answer** (REV-12), and during that time they ignore who asks. The hardware registry says how long. Until it ends, the app does not send anything: the button is off and says when the user can ask again.
- **Only a model with a buzzer can ring.** With a model that the registry does not know, the app does not offer it.

### 9.6 Protocol profile

The protocol constants are grouped in `ProtocolProfile`, which can be serialized to JSON. The app ships a default profile with the values published by Meshtastic; advanced mode lets the user edit it, validate it, export it and reset it. This is useful for derived firmwares, tests and future versions of the protocol without publishing an update.

| Field | Default value |
| --- | --- |
| UUID of the BLE service | `6ba1b218-15a8-461f-9fa8-5dcae273eafd` |
| UUID of `ToRadio` | `f75c76d2-129e-4dad-a1dd-7866124401e7` |
| UUID of `FromRadio` | `2c55e69e-4993-11ed-b878-0242ac120002` |
| UUID of `FromNum` | `ed9da18c-a800-4f66-a670-aa7547e34453` |
| Requested MTU | 512 |
| Frame start bytes (TCP and serial) | `0x94`, `0xC3` |
| Maximum frame size | 512 bytes |
| TCP port | 4403 |
| Serial speed | 115200 baud |
| Handshake timeout | 30 s (replaced by REV-07, see the note below) |
| Timeout per GATT operation | 10 s |
| Heartbeat interval (serial) | 60 s |
| Longest time until a node restarts to use its new configuration | 15 s |
| Minimum firmware | 2.5.0 |
| Last tested firmware | 2.8.4 |
| Coordinate scale | 1e-7 |
| Key of a private channel | 32 bytes |
| Longest name of a channel | 11 bytes |
| Longest name of a node, long and short | 39 and 4 bytes |
| Most administrators of a node | 3 |
| Regions that a new node can have, with their countries | Those of Meshtastic for the whole band of each country |
| Broadcast address | `0xFFFFFFFF` |

**The profile of the user.** What the user changes is a JSON document in the private folder of the app, with the same fields as that of the app, so it can go to a file and come from one. It is not a setting, so it is not in the backups. The connection reads the profile once, so a change waits until the app starts again, and the screen says so. A document that is not valid, or that a newer version of the app no longer understands, does not count: the app goes back to its own and writes it in the event log.

The UUIDs have been checked against the [client API documentation](https://meshtastic.org/docs/development/device/client-api/). The values that are times are design decisions, adjustable after the field tests.

**Handshake timeouts and the SDK.** With option A of ADR-001, the engine applies its own fixed timeouts: 20 s of inactivity and 200 s in total for the configuration stage, and 30 s and 600 s for the node database. The profile cannot change those. They meet the intent of REV-07 (a slow but continuous handshake does not time out). The profile keeps its two fields as an outer limit for the whole handshake: our transports measure them and close the connection when either is exceeded, so the timeouts of the SDK are only a safety net (S1-T04).

### 9.7 Compatibility and evolution of the protocol

- The version of the protocol models is pinned in the version catalogue and updated deliberately, never automatically.
- Contract tests with real packets captured from each hardware model (reference files in `:core:mesh`), which must still decode after each update.
- Unknown or new fields are ignored without error; an incompatible change is detected through the firmware version and the user is warned.
- The app also runs against the real firmware, without a radio. A nightly workflow does it with the newest versions, and the results are in the [compatibility matrix](COMPATIBILITY.md) (REV-20).
- A gateway that is older than the minimum version can not be used. One that is newer than the last tested version works, and the gateways screen says it.

### 9.8 Interval profiles of the collar

Each collar works with one of three interval profiles: normal, outing and search. The app changes the profile through remote administration and always restores the previous one. Each profile sets both the broadcast interval and the GPS reading interval: if the GPS is read less often than the broadcast, the collar repeats the same position and the short interval is useless.

| Profile | Position broadcast | GPS reading | When it is used |
| --- | --- | --- | --- |
| Factory (not provisioned) | Smart broadcast: after moving at least 100 m and with a minimum of 30 s between broadcasts; at rest, every 15 min | Every 2 min | Newly bought collar ([Meshtastic default values](https://meshtastic.org/docs/configuration/radio/position/)) |
| Normal | Every 60 s, fixed | Every 30 s | Daily use (provisioning template) |
| Outing | Every 30 s | Every 15 s | During an outing, if the user turns on outing mode for that animal |
| Search | Every 15 s | Every 5 s | Lost animal: button or critical alert |

The intervals of the normal, outing and search profiles are configurable defaults (Appendix A).

**The profiles need a private channel.** When the channel that carries the positions is public (its key is the one that everyone knows), the recent firmware (2.7.26 and 2.8.4, but not 2.7.15) does not keep a short interval: it accepts it, and after the next restart the interval is one hour. With a private key it stays. It is measured with the real firmware in S4-T09 ([compatibility matrix](COMPATIBILITY.md)). So the collars and the gateway share a main channel with a key of their own (RF-PRV-04), in both network modes. The nodes of other people still repeat its packets if the region, the preset and the frequency slot are the same. The slot depends on the name of the main channel unless it is set, so provisioning sets it in the shared mode. The isolated mode uses another preset too, because `EU_868` has a single slot (ADR-013).

```mermaid
stateDiagram-v2
    [*] --> Normal
    Normal --> Outing: start outing with outing mode
    Outing --> Restoring: end outing
    Normal --> Search: turn on search
    Outing --> Search: turn on search
    Search --> Restoring: found, turn off or maximum time
    Restoring --> Normal: confirmed and no active outing
    Restoring --> Outing: confirmed and outing active
    Restoring --> OutOfSync: no confirmation after the retries
    OutOfSync --> Restoring: the collar is heard again
```

Rules:

- **Private channel first.** The app does not offer the outing and search profiles for a collar whose main channel is public, and says why (`CMD-005`).
- **Read before changing.** The app stores the interval that the collar really has, not the one in the template, and restores that value. If the collar has never said it, nothing has changed in it and there is nothing to restore.
- **Only what this app wrote.** Another phone can also change the collar (REV-11). The app restores it only if it still has an interval that this app wrote, and never makes slower what another phone has made faster. When it reads the collar for the first time and it is as fast as what its owner says (§9.9), or faster, the interval to restore is the one of the owner (ADR-016).
- **Never slower than its own.** A profile only makes a collar faster. If the collar already reports more often than the profile, it keeps its interval, also when a search ends in the middle of an outing.
- **Outing mode is a choice of each animal.** It is in the form of the animal and in the list of who goes to a new outing. The app follows it at once, so it can also change in the middle of an outing. Search has priority, and when it ends the collar goes back to the outing profile if the outing is still active.
- **Real confirmation.** A change is considered applied when the administration response arrives or when the positions start arriving at the new pace. Until then the interface shows "pending". The pace can only confirm a faster profile: a collar that goes quiet looks the same as one that has gone back to a slow interval.
- **The command needs range.** If the collar is out of coverage, the change is queued and resent as soon as any of its packets is heard, directly or through the mesh. That is why, for risky outings, it is better to turn on outing mode from the start.
- **Restoring insists.** It is tried every `cmd.intervalRestoreRetrySec` even if the collar is not heard, up to `cmd.intervalRestoreMaxRetries` more times. Then the collar is out of sync, and the app tries again each time that it hears it.
- **The app does not leave before the collar.** The connection and its service go on in the background while a collar has a fast profile or goes back from one, also without an outing, until the collar confirms or is out of sync. If the gateway is not connected, nobody can try: after the time that all the retries would take, the collar is also out of sync, and the user knows it.
- **The collar restarts.** The firmware saves the change and restarts a few seconds later, so each change of profile silences the collar for a while and its GPS starts again. If the collar already has the intervals, the app writes nothing.
- **Smart broadcast stays as it is.** It only adds packets between two of the fixed ones.
- **Both nodes need the key of the other.** The nodes say theirs through the mesh, but at most every ten minutes. Until then the order fails and the app tries it again. Provisioning can give each one the key of the other at once.
- **Receiver on.** The collar must keep its radio listening between broadcasts to receive commands. The provisioning template does not enable power saving modes that turn the radio off; this is verified in the first field test for each collar model.
- **Visible cost.** Before turning on a faster profile, the app shows the estimated airtime per packet (computed with the parameters of the active LoRa preset), the resulting percentage of the duty cycle and the estimated battery life of the collar from its battery trend.
  - The airtime is the formula of Semtech (application note AN1200.13), checked against the [driver that Semtech publishes](https://github.com/Lora-net/sx126x_driver/blob/master/src/sx126x.c), for the size of a position with the flags that the collar sends. The limit of the duty cycle is the one of the region, and the app warns if the collar would go over it, because its firmware then stops talking.
  - The battery life starts from how fast the charge has gone down lately, with the voltage if the hardware registry knows its curve. The radio adds its extra airtime, and the GPS adds all its consumption, as if it had been off until now. So the result is a minimum. If something of this is not known, the app says so instead of giving a number.
- **Never forgotten.** Search mode has a maximum time. If the restoration fails, a notification says so, and the animal stays marked as "out of sync" on the map and in the list until its collar confirms its own interval.

### 9.9 Owner and administrators of a collar

A collar obeys at most three nodes, whose public keys it stores. Two people who go out together can both need to give it orders, so the app shows who can and lets its owner change it (RF-EXP-05, ADR-016).

- **The owner** is whoever set up the collar with the app for the last time. The app stores their gateway, with its name and its key, the intervals of the normal profile and the date. That goes in the group package and in the backups. If two phones say different things about a collar, the last date is good.
- **The list is that of the collar.** The app asks for it the first time that the user opens the screen, and when they ask for it. It shows the name of each node, which one is that of the phone and which one is that of the owner, and when the collar said it.
- **The owner decides.** Only their phone offers to add or remove. Without a known owner, that of any administrator does. The node of the phone itself is never removed.
- **Adding needs a node that the gateway has heard**, with its key and that is not a collar. The app says before what that node will be able to do. If there is no room for another one, the order fails with `CMD-006`.
- **Nothing else changes.** The firmware keeps the administrators next to the private key of the collar, and only accepts them together. The app reads all of it and writes it back with only the list changed. Up to the firmware 2.7, the private key comes in the answer and has to go back, or the collar makes another one and nobody understands it. From 2.8.0 the collar never says its private key through the mesh, and keeps it when a change does not bring one.
- **It is an agreement between apps.** For the firmware all the administrators are equal, and any other app can change the list.

### 9.10 Bluetooth of the nodes

No node that the app sets up keeps the PIN of the factory (RF-PRV-08, ADR-018).

- **A PIN for each one.** A node with the PIN of the factory (`factoryPin` in the protocol profile) or without any gets a random one of six digits. One that already has its own, or that shows another one each time on its screen, stays as it is.
- **The phone stores it first**, in `SecretStore`, and only then writes it in the node. If it cannot store it, it writes nothing.
- **The app gives it to Android** when it pairs with a node that it knows. If the PIN is wrong, it does not give it again, and the user writes it.
- **With `prv.nodeBluetooth` = disabled**, a new collar turns off its Bluetooth after it has obeyed an order by radio, and never before. The node of the user and the repeaters keep it.
- **By radio**, the owner of a collar can see how its Bluetooth is, turn it off, and turn it on with a PIN of its own. Changing it uses two transmissions of the budget.
- **The app warns** when the connected node or a collar asks for the PIN of the factory or for none.

### 9.11 Copy of a collar

If somebody resets a collar, the app can leave it as it was (RF-PRV-06, ADR-019).

- **What it has:** everything that the app writes in a collar, without the network, which belongs to the group, and without the PIN, which is in `SecretStore`.
- **When it is stored:** after each setup, with what the collar says that it has, and when the collar answers by radio which nodes it obeys or how its Bluetooth is. The temporary intervals of §9.8 never go into it.
- **How it comes back:** the assistant of UJ-02 sees that the collar has no region, or that it obeys none of those that it obeyed, and chooses its copy. The user sees the changes before anything is written, and can choose another copy or none.
- **A reset can give another number to the node** (firmware 2.8), so a collar from the factory can also take the copy of another one.

## 10. Domain and data model

The model separates the **animal** (what matters to the user) from the **node** (the hardware that broadcasts). The assignment between them has a history, so changing an animal's collar does not break its history. Preferences live in DataStore, secrets are encrypted with the Keystore, and everything else is in Room.

### 10.1 Entity-relationship diagram

```mermaid
erDiagram
    SUBJECT ||--o{ NODE_ASSIGNMENT : has
    NODE ||--o{ NODE_ASSIGNMENT : assigned_in
    SPECIES ||--o{ SUBJECT : classifies
    SUBJECT_GROUP ||--o{ GROUP_MEMBER : groups
    SUBJECT ||--o{ GROUP_MEMBER : belongs
    NODE ||--o{ POSITION_FIX : emits
    SUBJECT ||--o{ POSITION_FIX : locates
    NODE ||--o{ TELEMETRY : emits
    OUTING ||--o{ POSITION_FIX : groups
    OUTING ||--o{ OUTING_SUBJECT : includes
    OUTING ||--o{ OUTING_GAP : misses
    SUBJECT ||--o{ OUTING_SUBJECT : takes_part
    ALERT_RULE ||--o{ ALERT_EVENT : triggers
    SUBJECT ||--o{ ALERT_EVENT : affects
    OUTING ||--o{ ALERT_EVENT : records
    GEOFENCE ||--o{ ALERT_RULE : used_by
    GATEWAY }o--|| PROTOCOL_PROFILE : uses
    MAP_SOURCE ||--o{ OFFLINE_REGION : originates
    NODE ||--o{ COMMAND_LOG : receives
    NODE ||--o| OWNED_COLLAR : belongs_to
    NODE ||--o| COLLAR_ADMINISTRATORS : obeys

    SUBJECT {
        uuid id PK
        string name
        uuid speciesId FK
        int colorArgb
        string iconKey
        string photoUri
        string notes
        string identification
        int expectedIntervalSec "nullable, inherits global"
        int staleAfterSec "nullable, inherits global"
        int leashDistanceM "nullable, inherits global"
        int lowBatteryPct "nullable, inherits global"
        bool archived
    }
    NODE {
        long nodeNum PK
        string userId
        string longName
        string shortName
        string hwModel
        string role
        bytes publicKey
        string firmware
        instant lastHeardAt
        float lastSnr
        int lastRssi
        int hopsAway
        int batteryLevel
        bool hidden
    }
    NODE_ASSIGNMENT {
        uuid id PK
        uuid subjectId FK
        long nodeNum FK
        instant assignedAt
        instant unassignedAt "nullable"
        bytes publicKey "nullable, the one that the user trusts"
        bytes newKey "nullable, waits for the user (15.2)"
    }
    POSITION_FIX {
        long id PK
        long nodeNum FK
        uuid subjectId FK "nullable"
        uuid outingId FK "nullable"
        int latE7
        int lonE7
        int altitudeM
        instant fixTime
        instant rxTime
        bool timeApproximate
        int precisionBits
        int pdop
        int satsInView
        float snr
        int rssi
        int hopsAway
        long packetId
        uuid gatewayId
    }
    TELEMETRY {
        long id PK
        long nodeNum FK
        instant rxTime
        int batteryLevel
        float voltage
        float channelUtil
        float airUtilTx
    }
    OUTING {
        uuid id PK
        string name
        instant startedAt
        instant endedAt "nullable"
        string notes
        string gatewayId "nullable, the last one that the user carried"
    }
    OUTING_GAP {
        long id PK
        uuid outingId FK
        instant startedAt
        instant endedAt "nullable while the app has not recovered"
    }
    ALERT_RULE {
        uuid id PK
        string type
        string scope
        string paramsJson
        string severity
        int cooldownSec
        bool enabled
        bool outingOnly
    }
    ALERT_EVENT {
        uuid id PK
        uuid ruleId FK
        uuid subjectId FK
        uuid outingId FK
        instant triggeredAt
        instant acknowledgedAt
        instant resolvedAt
        string payloadJson
    }
    GATEWAY {
        uuid id PK
        string displayName
        string transport "BLE, TCP or USB"
        string address
        int number "nullable, TCP port or USB speed"
        uuid profileId FK "with editable profiles"
        bool isDefault
        long nodeNum
    }
    COMMAND_LOG {
        uuid id PK
        long nodeNum FK
        string type
        string priority
        string status
        instant queuedAt
        instant sentAt "nullable, it counts for the budget"
        instant finishedAt "nullable"
        string errorCode "nullable"
        string administratorKey "nullable, the one that it adds or removes"
    }
    OWNED_COLLAR {
        long nodeNum PK
        long ownerNodeNum "the gateway with which it was set up"
        string ownerName
        string ownerShortName
        string ownerKey
        int positionSecs "of its normal profile"
        int gpsSecs
        instant setUpAt
    }
    COLLAR_ADMINISTRATORS {
        long nodeNum PK
        string keys "public ones, as the collar said them"
    }
    MAP_SOURCE {
        string id PK
        string kind
        string strategy
        string urlTemplate
        string attribution
        string policyJson
        string origin
    }
    OFFLINE_REGION {
        uuid id PK
        string sourceId FK
        string kind "with the next two, how it is drawn without the catalogue"
        string styleFamily "nullable"
        string attribution
        string name
        string bboxWsen
        int minZoom
        int maxZoom
        string filePath
        long sizeBytes
        string status
        string version "nullable, of the map in the source"
        instant downloadedAt "nullable"
        string errorCode "nullable, what stopped the last download"
    }
```

Auxiliary entities not drawn: `SPECIES` (editable catalogue), `SUBJECT_GROUP` and `GROUP_MEMBER`, `OUTING_SUBJECT`, `GEOFENCE` (GeoJSON geometry; a circle is a point with a radius apart), `USER_MARKER` (name, icon and position), `PROTOCOL_PROFILE` (JSON) and `PACKET_LOG` (diagnostics). `OUTING_SUBJECT` also says if the user left an animal out of the activity.

### 10.2 Modelling decisions

- **`subjectId` denormalised in `POSITION_FIX`:** it is resolved from the active assignment when the position is received. That way the map queries need no joins, and reassigning a collar does not rewrite the past.
- **Coordinates as integers (1e-7):** they are stored as they arrive, without floating point loss; the conversion to degrees happens in the domain.
- **Two times per position:** `fixTime` (when it was computed) and `rxTime` (when it arrived). The age is computed from `fixTime`, unless it is marked as approximate.
- **Rules with JSON parameters:** each rule type defines its own versioned schema; adding a new type does not require migrating the table.
- **Secrets outside Room:** channel keys, map API keys and passwords are stored encrypted elsewhere; Room stores only a reference.

### 10.3 Indexes

| Table | Index | Query it speeds up |
| --- | --- | --- |
| `POSITION_FIX` | (`subjectId`, `fixTime`) | Last position and track of each animal |
| `POSITION_FIX` | (`outingId`, `subjectId`, `fixTime`) | History and export of an outing |
| `POSITION_FIX` | Unique (`nodeNum`, `dedupKey`): packet ID or, if there is none, time of the fix and coordinates (REV-04) | Persistent deduplication |
| `POSITION_FIX` | (`nodeNum`, `fixTime`) | Observed interval of a collar (REV-03) |
| `TELEMETRY` | (`nodeNum`, `rxTime`) | Last battery of each collar |
| `NODE_ASSIGNMENT` | (`nodeNum`, `unassignedAt`) | Resolve the animal of an incoming position |
| `ALERT_EVENT` | (`outingId`, `triggeredAt`) | Alert log of an outing |
| `COMMAND_LOG` | (`nodeNum`, `queuedAt`) | Last command of each collar |
| `COMMAND_LOG` | (`sentAt`) | Budget of transmissions |
| `COMMAND_LOG` | (`finishedAt`) | Commands that have not finished |

### 10.4 Data retention

| Data | Default policy (configurable) |
| --- | --- |
| Positions of an outing | Kept until the user deletes the outing |
| Positions outside outings | 30 days. The last one of each animal stays, because it can be the only trace of a lost one |
| Nodes that no animal has worn, with their last position | 24 hours after they were last heard. The gateways that the user has saved and the hidden nodes stay |
| Telemetry | 30 days |
| Packet log (diagnostics) | Ring buffer of 10,000 entries |
| Command log | 30 days after each command ends |
| Alerts | With their outing; outside outings, 90 days after each one ends |

A WorkManager task applies the retention once a day, also with the app closed, if the phone has enough battery. It deletes in small batches, so that a position that arrives meanwhile does not wait, and looks for an active outing before each one: then it leaves the rest and tries again an hour later. The packet log has its own limit, each time that it grows. The nodes of other people are few and small, so the app forgets them every hour while it is open.

### 10.5 Migrations

- Each schema change increments the Room version and comes with a migration, tested with `MigrationTestHelper`. Room generates those that only add tables or columns, and the rest are written by hand.
- The JSON schema of each version is exported to the repository.
- Destructive migration is forbidden in release builds.

### 10.6 Activity: derived metrics

Activity metrics are derived data: they are computed from the stored positions, saved with the version of the algorithm that produced them, and recomputed if the algorithm changes or the outing is edited. The original positions are never modified.

**A limitation that the app explains to the user.** Distance is measured in a straight line between consecutive positions. A dog that zigzags between two broadcasts covers more than what is measured, so the distance is a minimum and depends on the sampling interval. That is why each metric shows the median interval with which it was computed, and why outing mode (section 9.8) exists to improve accuracy when the user wants it.

#### Algorithm per animal and outing

1. **Selection:** positions of the animal within the outing (respecting the trim), sorted by fix time.
2. **Quality:** positions with an uncertainty radius greater than `stats.maxUncertaintyM` are discarded.
3. **Impossible jumps:** a position is discarded if the speed needed since the last valid one exceeds the species' `stats.maxSpeedKmh`.
4. **Gaps:** if more than `stats.gapFactor` × the expected interval passes between two positions, the segment is a gap: it adds no distance, moving time or climb and is drawn dashed. Here the expected interval is the longer of that of the animal (`fresh.expectedIntervalSec`) and the median of its positions. This way a slow tracker is not full of gaps, and neither is the rest of an outing in which a search made the tracker faster for a while.
5. **Jitter at rest:** displacements smaller than `stats.stationaryJitterM` add no distance. They are measured from the last position that counted, not from the previous one, so an animal that walks slowly with a fast tracker also adds up.
6. **Distance:** geodesic sum of the valid segments.
7. **Moving time:** sum of the duration of the segments with speed ≥ `stats.movingSpeedKmh`.
8. **Speeds:** total average (distance over duration, without the gaps), moving average and maximum. The maximum is taken over the moving average of `stats.speedSmoothingFixes` segments in a row, so that a GPS error does not inflate it. If there are never so many in a row, it uses those that there are.
9. **Elevation:** altitude smoothed with a moving median of `stats.elevationSmoothingFixes` positions and accumulated with `stats.elevationHysteresisM` hysteresis, from the bottom to the top of each slope. Depending on `stats.elevationSource`, the GPS altitude is used, or that of the downloaded elevation model, which is more stable. In automatic mode the model is used if it covers all the positions. Otherwise the GPS is used for all of them, because going from one to the other would look like a climb.
10. **Maximum distance away:** distance to the user at each fix, with the user's position interpolated on their own track at the time of the fix. The fixes inside a gap of the user's track do not count, because nobody knows where the user was.
11. **Data quality:** median interval, percentage of the outing's time covered by valid segments and number of gaps, summarised as high, medium or low. It is high with a coverage of `stats.quality.goodCoveragePct` or more and an interval of `stats.quality.goodIntervalSec` or less, and low with a coverage under `stats.quality.poorCoveragePct` or an interval over `stats.quality.poorIntervalSec`.

The same code is used in two modes: incremental (`ActivityAccumulator`, one position at a time, for the live statistics) and full (when the outing ends or is edited). A test guarantees that both give the same result. The user's own track goes through the same algorithm, without the maximum distance away.

#### The user's own track

During an outing the app asks for a location every `stats.userTrack.intervalSec`, from the phone or from the gateway as `loc.useGatewayGps` says, and stores it if the user has moved `stats.userTrack.minDistanceM`. At rest it stores fewer points, but always one before the time without them would be a gap: otherwise nobody could know how far the animals were from a user who rests. It works with the screen off, inside the foreground service.

#### New tables

```mermaid
erDiagram
    OUTING ||--o{ ACTIVITY_STATS : summarises
    SUBJECT ||--o{ ACTIVITY_STATS : has
    OUTING ||--o{ USER_TRACK_POINT : records
    NODE ||--o| TRACKER_INTERVAL_STATE : controls

    ACTIVITY_STATS {
        long id PK
        uuid outingId FK "one row per outing and animal"
        uuid subjectId FK "null = the user"
        int algorithmVersion
        double distanceM
        long durationMs
        long movingTimeMs
        double movingSpeedKmh "null if they never moved"
        double maxSpeedKmh
        double gainM "null, as the next three, without altitudes"
        double lossM
        double lowestM
        double highestM
        double farthestM "null if nobody knows where the user was"
        int fixCount "the good ones"
        long medianIntervalMs
        int gapCount
        long gapTimeMs
        int coveragePct
        string quality "HIGH, MEDIUM, LOW"
    }
    USER_TRACK_POINT {
        long id PK
        uuid outingId FK
        instant time "one of each moment"
        int latE7
        int lonE7
        double altitudeM
        double accuracyM
    }
    TRACKER_INTERVAL_STATE {
        long nodeNum PK
        string profile "NORMAL, OUTING, SEARCH"
        string status "PENDING, CONFIRMED, RESTORING, DESYNCED"
        int requestedPositionSecs
        int requestedGpsSecs
        int originalPositionSecs "null until the collar says it"
        int originalGpsSecs
        string written "the intervals that this app wrote"
        bool smartBroadcast
        int attempts
        instant requestedAt
        instant attemptedAt
        instant confirmedAt
        instant failedAt "it is out of sync since then"
        instant expiresAt
    }
```

Changes to existing tables: `OUTING` adds `cutFrom` and `cutUntil`, both optional, and `revision`; `OUTING_SUBJECT` adds `isLeftOut`. `ACTIVITY_STATS` is the only place of the maximum distance away. Totals per period and records are obtained from the rows of `ACTIVITY_STATS`, without their own tables. The domain adds them up instead of a query, because the days, weeks and months depend on the time zone of the phone and on `stats.weekStartsOn`, and an animal has few outings.

#### When it is computed

- **While the outing goes on**, nothing is stored. `LiveActivity` reads what the outing already has and then only what arrives, and gives new numbers with each position. The map sheet and the summary use it.
- **When it ends**, `ActivityKeeper` computes everything again from the positions and stores it. It works while the process lives and looks for the finished outings without a row of the current `algorithmVersion`: the one that has just ended, the one that the user has edited, those of a restored backup and, with a better algorithm, all of them. It needs no `WorkManager`, because an outing takes less than a second, and what an interruption leaves half done is still pending the next time.
- **When what it depends on changes**, the outing loses its rows and `revision` goes up, in the same transaction. That happens if the user trims the outing or leaves an animal out, and if a position of the outing arrives late. A computation that began before that change cannot store its result, because it carries the old `revision`.

A change of the `stats.*` parameters only affects what is computed later. The past stays as the user saw it.

### 10.7 Range test

The range test (RF-DIA-03) has no mode and no tables of its own. An outing already stores how each position was heard (`rssi`, `snr`, `hopsAway`) and where the user was, and the user carries the gateway that hears. `RangeBook` puts both together when somebody looks at it, so it also works with the outings from before.

- **What counts:** the positions that the gateway heard from the collar itself (`hopsAway` = 0), with their RSSI. The signal of a repeated packet is that of the repeater. The screen says how many positions do not count, and why.
- **Distance:** from the position of the collar to that of the user when the packet arrived, between the two points of the track around that moment. Without a track then (§10.6), or if the position is older than what the collar should take to send another one, there is no distance.
- **Impossible positions** do not count, as in the activity. Otherwise, the worst error of the GPS would be the record of the test.
- What the user leaves out of the activity counts here: the collar was heard all the same, and a test with the collar on a post should not be in the totals of the animal.
- **Result:** a dot for each position in two charts, RSSI and SNR against the distance, with a line through the median of each band of distances, a table with the same values, and the map. There, a larger dot is a stronger signal, on the same scale as the signal meter (`search.signalWeakDbm`, `search.signalStrongDbm`).
- The packets that nobody heard are unknown, because `tpl.tracker.positionFlags` does not ask the collars to number their positions (`SEQ_NO`), to keep the packets short. So the test does not give a percentage of lost packets.

## 11. State machines and flows

Five state machines govern the behaviour of the app: connection, freshness of the animal, outing, map download and remote command. Each one is implemented as a pure domain class with explicit transitions and tests that cover every transition, invalid ones included.

### 11.1 Connection to the gateway

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> Scanning: search
    Scanning --> Idle: timeout or cancel
    Idle --> Connecting: connect(target)
    Scanning --> Connecting: connect(target)
    Connecting --> Bonding: needs PIN
    Bonding --> Connecting: paired
    Bonding --> Failed: wrong PIN
    Connecting --> Handshaking: link established
    Handshaking --> Ready: configuration complete and validated
    Handshaking --> Incompatible: validation failed
    Incompatible --> Handshaking: configuration corrected
    Handshaking --> SettingUp: the user is setting up this node
    SettingUp --> Reconnecting: link lost
    SettingUp --> Disconnecting: back to the gateway
    Incompatible --> Idle: the user dismisses
    Handshaking --> Reconnecting: timeout
    Ready --> Reconnecting: link lost
    Connecting --> Reconnecting: recoverable error
    Bonding --> Reconnecting: recoverable error
    Incompatible --> Reconnecting: link lost
    Reconnecting --> Connecting: wait elapsed
    Reconnecting --> Idle: cancel or background policy
    Ready --> Disconnecting: disconnect
    Connecting --> Disconnecting: cancel
    Bonding --> Disconnecting: cancel
    Handshaking --> Disconnecting: cancel
    Disconnecting --> Idle
    Failed --> Idle: cause resolved
    Idle --> Failed: Bluetooth off or permission revoked
```

**SettingUp** is the visit to a new collar (UJ-02). It has everything that the app needs to configure the node, also if it has no region yet, but nothing arrives from it as if it were the gateway, and nobody can give orders through it. When the visit ends, the app goes back to the gateway that it had.

The machine follows one gateway at a time: the default one when the app opens (RF-CON-05), or the one that the user chooses after that. Choosing it again starts a new attempt. The choice lasts as long as the process.

From any state that has a gateway (Connecting, Bonding, Handshaking, Ready, SettingUp, Incompatible, Reconnecting) and from Scanning, a cause that the user must resolve also leads to Failed. The diagram leaves those arrows out so that it can be read. An input that has no arrow is ignored and logged.

- **Reconnecting** applies exponential backoff with jitter: configurable minimum, maximum and factor. With an active outing there is no limit of attempts. The default maximum is 20 s, not more: the gateway can come back into range just after an attempt, and the wait counts for the 30 s of RF-CON-06.
- **Failed** is used only for causes that the user must resolve (Bluetooth off, a permission revoked, wrong PIN, a pairing that the gateway has forgotten, a device that is not a gateway, firmware too old to talk to). Each cause has its message and its action. When Bluetooth or its permission come back, the app connects again without asking.
- System events (Bluetooth on or off, permission granted) become inputs of the machine, not scattered logic.

### 11.2 Freshness of an animal's position

Freshness is computed from the age of the last position and the effective expected interval `E` of the animal: that of the confirmed profile of its collar or, if there is none, the observed median or the expected interval of the settings (REV-03). When a collar is back to its own interval, that interval counts until there are enough positions to observe its pace. With smart broadcast on, its own interval says nothing about its pace, so only the observed one counts. A position that comes only from the node database of the gateway is never "Live" (REV-04), and "Lost" never depends on the age alone (REV-06).

```mermaid
stateDiagram-v2
    [*] --> NoData
    NoData --> Live: first position
    Live --> Delayed: age > factor x E
    Delayed --> Stale: age > stale threshold
    Delayed --> Live: new position
    Stale --> Live: new position
    Stale --> Lost: critical alert or manual mark
    Live --> Lost: critical alert or manual mark
    Delayed --> Lost: critical alert or manual mark
    Lost --> Live: alerts resolved and mark removed
```

| State | Condition | Presentation |
| --- | --- | --- |
| No data | No position has ever been received | Only in the list, with the notice "waiting for first position" |
| Live | Age ≤ factor × E (default factor 1.5) | Solid marker with the animal's colour |
| Delayed | Between the previous limit and the stale threshold | Marker with a dashed outline and a clock badge |
| Stale | Age > stale threshold | Semi-transparent marker, question mark badge and the age highlighted |
| Lost | Active critical alert about where it is (not its battery or its speed) or marked by the user | Marker with a pulsing ring and an alert badge; it appears first in the list |

A domain timer (`FreshnessTicker`, configurable interval) re-evaluates freshness even if no packets arrive: the absence of data is information too.

### 11.3 Packet ingestion

```mermaid
flowchart TD
    A[FromRadio bytes] --> B{Does it decode?}
    B -- No --> B1[Diagnostics log and discard]
    B -- Yes --> C{Which content?}
    C -- configuration or nodes --> C1[Update gateway and nodes]
    C -- packet --> D{Decrypted by the gateway?}
    D -- No --> D1[Count as third-party traffic]
    D -- Yes --> E{Duplicate within the window?}
    E -- Yes --> E1[Update route metrics and discard]
    E -- No --> F{Port?}
    F -- Position --> G{Valid position?}
    G -- No --> B1
    G -- Yes --> H[Normalise time and precision]
    H --> I[Resolve animal through the active assignment]
    I --> J[Transaction: insert position and update node]
    J --> K[Evaluate the animal's alerts]
    F -- NodeInfo --> L[Update node]
    F -- Telemetry --> M[Insert telemetry and evaluate battery]
    F -- Routing or Admin --> N[Resolve the pending command]
    F -- other --> B1
```

Ingestion runs in a single sequential consumer per gateway, which guarantees order and avoids race conditions in the deduplication.

### 11.4 Lifecycle of an outing

```mermaid
stateDiagram-v2
    [*] --> Preparing: new outing
    Preparing --> Active: start
    Preparing --> [*]: cancel
    Active --> Recovering: the process dies
    Recovering --> Active: service restored
    Active --> Finished: end
    Finished --> [*]
```

The "Active" state is stored in Room. On start, the app looks for active outings and, if there is one, restarts the foreground service before showing the interface.

### 11.5 Download of a map region

```mermaid
stateDiagram-v2
    [*] --> Queued
    Queued --> Downloading: there is network and space
    Queued --> Paused: pause
    Downloading --> Paused: pause, no network or time limit of Android
    Paused --> Queued: resume or the network returns
    Downloading --> Verifying: all blocks received
    Verifying --> Completed: integrity correct
    Verifying --> Queued: integrity failed, retry
    Verifying --> FatalError: integrity failed twice in a row
    Downloading --> RetryableError: network or server error
    RetryableError --> Queued: exponential backoff
    Downloading --> FatalError: no space or source policy
    FatalError --> Queued: the user tries again
    Completed --> Outdated: new version of the source
    Outdated --> Queued: update
    Queued --> Cancelled: cancel
    Downloading --> Cancelled: cancel
    Cancelled --> Queued: the user wants it again
```

The user can also cancel in `Paused`, `Verifying`, `RetryableError` and `FatalError`. If they cancel an update, the region goes back to `Outdated` and keeps the map that it had. A region that was downloading when the process died goes back to the queue.

Downloaded blocks are written to a temporary file with a progress journal; only after verification is it moved atomically to its final location. A half-finished region never reaches the map. An update is another file: the map that is on screen does not change until the new one is complete, and then the old one is deleted.

A download goes on where it was also on another day, when the source already has a newer map in another address. If that address stops answering, the others are tried after some attempts, and the download starts again.

`Outdated` is only for the maps older than `maps.updateAfterDays` whose source has another version. Some sources publish a map every day, and nobody wants to download their mountains again each day. The app never updates a map by itself.

### 11.6 Remote command

```mermaid
stateDiagram-v2
    [*] --> Queued
    Queued --> Sent: budget available and gateway queue free
    Queued --> Expired: timeout in the queue
    Sent --> Acknowledged: ACK from the mesh
    Sent --> Failed: NAK or routing error
    Acknowledged --> Answered: the expected response arrives
    Sent --> Answered: the response arrives without a prior ACK
    Acknowledged --> Expired: no response within the timeout
    Sent --> Expired: no ACK or response
```

The state of each command is shown in the interface with text, not only with an icon, and is recorded in `COMMAND_LOG`.

## 12. Offline maps

Every downloaded or imported region ends as a local PMTiles file, and MapLibre reads it directly from storage with the prefix `pmtiles://file://`, available since MapLibre Android 11.7 ([MapLibre documentation](https://maplibre.org/maplibre-native/android/examples/data/PMTiles/)). A single rendering path simplifies the code and the tests. PMTiles sources do not support MapLibre's native offline packs, so the app builds the local file itself.

### 12.1 Architecture of the map subsystem

```mermaid
flowchart LR
    subgraph CAT["Source catalogue"]
        B1["Bundled with the app"]
        B2["Remote, configurable URL"]
        B3["User sources"]
    end
    CAT --> REG["SourceRegistry: validates schema and policy"]
    REG --> ENG{"Strategy"}
    ENG --> PX["PmtilesExtractor: HTTP ranges over a remote file"]
    ENG --> XYZ["XyzTileDownloader: z/x/y tiles"]
    ENG --> IMP["FileImporter: user file"]
    PX --> W["PmtilesWriter"]
    XYZ --> W
    IMP --> V["Header validator"]
    W --> V
    V --> STORE["RegionStore: files and record in Room"]
    STORE --> STY["StyleComposer: JSON style with local sources and fonts"]
    STY --> ML["MapLibre"]
```

### 12.2 Acquisition strategies

| Strategy | For which sources | How it works | Size estimate |
| --- | --- | --- | --- |
| `PMTILES_EXTRACT` | Remote PMTiles files: vector, raster or elevation | Reads the header and the directories by HTTP ranges, computes the tiles that cover the area at each zoom, groups contiguous ranges into blocks and downloads them in parallel. It is the same algorithm as `pmtiles extract` | Exact before downloading: the directories give the size of each tile |
| `XYZ_TILES` | z/x/y tile servers whose terms allow offline use | Downloads tile by tile with limited concurrency, identification in the `User-Agent` and respect for the declared limits; writes a local PMTiles | Approximate, with the average size per zoom declared in the catalogue |
| `FILE_IMPORT` | The user's `.pmtiles` files, generated for example with Planetiler | System file picker, validation of header and tile type, copy to the app's storage | Size of the file |

The PMTiles extractor is written in pure Kotlin (without Android) in `:core:maps`, with tests against small reference files included in the repository.

### 12.3 Schema of the source catalogue

```json
{
  "schemaVersion": 1,
  "revision": 1,
  "sources": [
    {
      "id": "protomaps-basemap",
      "name": { "en": "OpenStreetMap (Protomaps)", "es": "OpenStreetMap (Protomaps)" },
      "kind": "VECTOR",
      "strategy": "PMTILES_EXTRACT",
      "urls": [
        "https://build.protomaps.com/{date}.pmtiles",
        "https://data.source.coop/protomaps/openstreetmap/v4.pmtiles"
      ],
      "date": { "pattern": "yyyyMMdd", "lookbackDays": 7 },
      "styleFamily": "protomaps-v4",
      "attribution": "© OpenStreetMap contributors, Protomaps",
      "license": "ODbL-1.0",
      "policy": {
        "offlineAllowed": true,
        "maxZoomOffline": 15,
        "maxBytesPerRegion": 2000000000,
        "requiresApiKey": false,
        "termsUrl": "https://docs.protomaps.com/basemaps/downloads"
      }
    }
  ]
}
```

The file is `catalog/map-sources.json` in the repository. The app comes with it, and `maps.catalogUrl` points to the published one.

- `schemaVersion` grows only when an older app could not understand the file. `revision` grows with each change: the app never replaces its catalogue with an older one, and one wrong source makes it reject the whole file.
- `urls` goes in order of preference (REV-18). If an address fails or does not have the version, the app tries the next one.
- `date` resolves the real address, where `{date}` is. The daily Protomaps builds change name and are kept only for a week ([Protomaps downloads](https://docs.protomaps.com/basemaps/downloads)), so the app tries dates backwards until it finds one that is available. The [mirror of Protomaps on Source Cooperative](https://source.coop/protomaps/openstreetmap) is older, but its address does not change.
- `tiles` is only for the servers with the strategy `XYZ_TILES`: the image format and the average size of a tile from some zooms on, to estimate the size of a region. Their addresses have `{z}`, `{x}` and `{y}`.
- `policy` is mandatory: without it, the source cannot be downloaded. The app never exceeds `maxZoomOffline` or `maxBytesPerRegion`.
- User sources require the user to accept explicitly that they have reviewed the provider's terms. The user writes their name, their attribution and one address, which has to be `https`. If it has `{z}`, `{x}` and `{y}` it is a tile server of images, and otherwise a PMTiles file. The app does not know the terms, so it asks for the maximum zoom that they allow, and applies the limits of the phone to the size.
- The providers' API keys are stored as secrets (section 15) and are inserted in the URL, where `{key}` is, only when downloading.

### 12.4 Proposed initial catalogue

| Source | Type | Offline download? | Status |
| --- | --- | --- | --- |
| Protomaps (OSM) | Vector | Yes, by extraction from the daily build | Verified: the documentation offers partial downloads with `pmtiles extract` |
| Standard openstreetmap.org tiles | Raster | **No**: its policy forbids downloading more than 250 tiles at zoom 13 or higher for offline use | Excluded from the catalogue |
| Thunderforest (Outdoors, Landscape) | Raster | Only with a paid plan that allows it and the user's key ([terms](https://www.thunderforest.com/terms/)) | Optional, disabled by default |
| Mapterhorn (Terrarium format) | Elevation | Yes, by extraction, up to zoom 12 | Provisional, until ADR-009 is decided. Every source that it uses is open data |
| Other elevation models (Terrarium format) | Elevation | Depends on the source | Terms to be verified before including |
| National topographic maps (for example, IGN in Spain) | Raster | Depends on the license of each agency | To be verified; recommended route: import a PMTiles generated by the user |

### 12.5 Area selection and limits

1. The user chooses the area in three ways: drawn rectangle, current map view or radius around a point.
2. They choose the maximum zoom; each additional level roughly doubles the size.
3. The app computes tiles and size, and checks three limits: the source's policy, a configurable global storage quota and the phone's free space with a safety margin.
4. If a limit is exceeded, the app proposes reducing the zoom or the area instead of failing.

- **An area cannot be chosen on an empty map.** Before the first download, the app offers a map of the whole world up to `maps.overviewZoom`, about 44 MB at zoom 6. The user can go on without it.
- **The estimate reads the index of the file**, not the tiles. For PMTiles it is the exact size, and it is measured once for all the zooms, so moving the zoom control needs no network. For a tile server it is the number of tiles by the typical size of each one, and the app says "about".
- **Several sources can be downloaded at once** with the same area, for example the map and the relief. Each one goes up to the zoom that its source allows, and becomes a region of its own.
- **The area has no turn**: while the user chooses it, north is always up, because a region is a rectangle of the globe.

**Import (RF-OFF-05).** The user picks a `.pmtiles` file with the system picker and the app keeps its own copy. It checks the header before copying and the whole index afterwards, and applies the same limits as in a download. The kind of map comes from the file: vector tiles need the layers of Protomaps v4, and images are a relief only if the metadata says that they are Terrarium or if the user says so later. An imported map has the source `file` and cannot be updated.

### 12.6 Styles and offline rendering

- `StyleComposer` generates the MapLibre JSON style at runtime: one source per active region, with the URL `pmtiles://file://<absolute path>`.
- No style makes network requests. The glyphs (fonts) of the most used alphabets are bundled in the app and referenced with `asset://`, and the rest come from the fonts of the phone (ADR-002). The app draws the map icons at runtime with the colours of the theme.
- The order of the layers, from bottom to top: UTM grid, ground of the vector maps, relief, names and places, raster maps, zones, uncertainty, tracks, other nodes, markers of the user, user and animals. An animal is never under a map.
- Four style variants are included: light, dark, outdoor high contrast and night.
- Only the regions near the current view are activated, at most 8 of each kind, to limit the number of simultaneous sources. They are activated before they come into view, because MapLibre loads the whole style again when the sources change.
- Each region keeps the kind, the style family and the attribution of its source. It is still drawn, with its attribution, if the source leaves the catalogue.
- Relief is added as a `raster-dem` source with a hillshade layer. It must be declared in the JSON style, because Android's programmatic API does not allow setting the encoding of the elevation model.

### 12.7 Storage and attribution

- Regions are stored in the app-specific files directory, because MapLibre needs a file path with range reads. They are deleted on uninstall, and the app warns about it.
- The offline maps screen shows the space used per region, the total, the quota (`maps.maxStorageMb`) and the free space of the phone.
- The attribution of each active source is always visible on the map and can be expanded with a tap. OpenStreetMap data requires attribution under the ODbL license.

## 13. Alert engine

Alerts are defined as declarative rules and evaluated by a pure domain function, without Android. Each evaluation receives the current state (positions, telemetry, user position, connection, time) and returns alert transitions. That makes it possible to test every case with a simulated clock and without hardware.

### 13.1 Rule types

| Type | Parameters | When it is evaluated | Default severity |
| --- | --- | --- | --- |
| `LEASH_DISTANCE` (virtual leash) | Maximum distance, hysteresis, number of consecutive positions to confirm, reference point (user or marker), marker for when nobody knows where the user is (optional) | New position of the animal or the user | Warning; critical when a configurable multiplier is exceeded |
| `STALE_POSITION` (no signal) | Stale threshold and lost threshold (inherited from the animal) | Freshness timer | Warning; critical when the lost threshold is exceeded |
| `LOW_BATTERY` | Threshold percentage and hysteresis | New telemetry | Informational |
| `GATEWAY_DISCONNECTED` | Seconds without a connection | Change of connection state and timer | Warning |
| `GEOFENCE` | Geofence, mode (exit or enter), confirmation | New position of the animal | Warning |
| `SPEED` | Threshold speed and sustained duration | New position of the animal | Informational |
| `IMMOBILE` (NF-02) | Duration, radius and minimum distance from the user | New position of the animal or the user | Warning |

Each rule has a **scope**: all the animals, one or several groups, or specific animals. It can apply always or only during outings. In an outing with a list of animals, a rule for outings leaves out those that are not on it.

The app comes with the virtual leash, no signal, the immobility and the gateway, only during outings, and with the low battery, always. The user can change them or turn them off, but not delete them.

### 13.2 Lifecycle of an alert

The state is kept per pair (rule, animal).

```mermaid
stateDiagram-v2
    [*] --> Inactive
    Inactive --> Pending: condition met
    Pending --> Inactive: condition no longer met before confirming
    Pending --> Active: confirmed by N positions or T seconds
    Active --> Acknowledged: the user acknowledges it
    Active --> Active: repetition if critical
    Active --> Resolved: condition false beyond the hysteresis
    Acknowledged --> Resolved: condition false beyond the hysteresis
    Resolved --> Cooldown
    Cooldown --> Inactive: end of the cooldown period
```

- **Pending** avoids false alarms from an isolated position with poor accuracy.
- **Hysteresis:** a 300 m leash with 30 m of hysteresis activates above 300 m and resolves below 270 m.
- **Cooldown:** prevents the same rule from triggering again for the same animal during the configured period, unless it is now more severe than the last time.
- **Escalation:** an alert can rise in severity (for example, from warning to critical) without creating a new event; the change is recorded. It has to be acknowledged again, and it does not go down until the alert ends.
- **Snooze:** the user can ask to be told again after `alert.snoozeSec`. Until then the alert is silent, unless it gets worse.
- **Confirmation:** the last `alert.confirmFixes` positions have to agree, both to start and to end. No counter is stored, so an alert goes on after Android closes the app.

### 13.3 Evaluation flow

```mermaid
sequenceDiagram
    participant SRC as Source: position, telemetry, connection or timer
    participant AE as AlertEngine
    participant RS as AlertStateStore
    participant DB as Room
    participant NT as Notifier
    SRC->>AE: input event
    AE->>RS: read applicable rules and current state
    AE->>AE: evaluate (pure function, injected clock)
    AE->>DB: persist transitions and alert events
    alt new active or escalated alert
        AE->>NT: present according to severity
    else alert resolved
        AE->>NT: update or remove the notification
    end
```

### 13.4 Severity and notifications

| Severity | Android channel | Default presentation |
| --- | --- | --- |
| Informational | `alerts_info` | Silent notification and in-app notice |
| Warning | `alerts_warning` | Sound and vibration once. Also "Tap to resume tracking", when Android stops the service in the middle of an outing (§8.3) |
| Critical | `alerts_critical` | High priority, full screen if the user grants it, repetition every N seconds until acknowledged |
| Progress | `map_downloads` | Silent. Progress of a map download, and how it ended |
| Service | `service_status` | Persistent service notification with the summary: live animals and connection state |

The user adjusts sound, vibration and the Do Not Disturb exception from the system settings of each channel; the app links directly to them. Each alert notification includes quick actions: **Acknowledge**, **View on map** and **Request position**. The last one asks the collar without opening the app, with the priority of a search, and a short message says if it could. The alert of a low battery does not have it, because one more position spends the little that is left.

An alert says the time of the last position and not its age, because a notification stays on screen and its text does not change. A critical one says the distance of now each time that it repeats.

The full screen covers the lock screen with the alert and nothing else, and opening the app asks to unlock the phone. Since Android 14 the user also has to allow it in the settings of the phone. Without it, it is a normal notification.

### 13.5 Degraded input data

- **No user position:** the virtual leash uses the user's last position if it is younger than the configured maximum age. If not, it uses that of the gateway, as `loc.useGatewayGps` says, and the alert and the map say so. If not, it uses the marker that the rule has for this case (for example, the car). If that does not exist either, the rule is paused and the map shows "Virtual leash inactive: no position of your own".
- **Position with approximate time:** it is evaluated, but the alert says so.
- **Low accuracy:** if the uncertainty radius exceeds the configured threshold, the position does not confirm an alert on its own. It only counts if the condition is true wherever the animal is within that radius.
- **Zone or marker that is gone:** it cannot happen, because the user cannot delete one that some rule uses, also if the rule is off.
- **Old position:** it says nothing about where the animal is, so the rules of distance, geofence and speed pause. That is what the rule of no signal is for.
- **Position of the node database:** it neither triggers nor resolves an alert (REV-04).
- **No connection with the gateway:** the silence is not that of the animals, so the rule of no signal pauses. After a cut, the animals have some time to be heard before it counts.
- **Tracker with an unknown pace:** until there is a confirmed interval, enough positions to observe it or a value that the user wrote for that animal, a silence needs `alert.unknownPaceSilenceSec` to count, because a factory collar at rest reports every 15 minutes. A factory collar that lies down after a walk can still give a warning, because its observed pace is that of the walk. Provisioning it solves this.

### 13.6 Zones and markers

- **Where a zone comes from:** the user draws a circle or the corners of a polygon on the map, or imports a GeoJSON file (RFC 7946). The import is all or nothing: if the app does not understand one of the areas of the file, it adds none and says so, because the user would miss it. Points and lines are not areas, so they do not count. An area of several parts gives one zone for each, and the holes of a polygon are kept.
- **Where a zone goes:** the user can save all the zones and the markers in a GeoJSON file. The format has no circles, so a round zone is a point with its radius in metres in `radiusM`, and the app reads it back. The markers are points with their icon, and the import does not read them.
- **A marker as the centre of a zone:** the map of the form goes to the marker, and the zone takes its position. It does not follow the marker afterwards.
- **A marker as the reference of a leash:** the rule keeps the identifier of the marker, so it follows it.
- A new place starts where the user is, or else where the animals were the last time. Without either, the user has to move the map before saving.

### 13.7 Immobility

An animal that does not move far from the user may have lost its collar, or need help (NF-02). The rule fires when all this is true:

- **It has been still for long enough:** the positions from the last one back to `alert.immobile.durationMin` before are within `alert.immobile.radiusM` of their median point. The time is counted between positions, and not until now, because nobody knows what the animal does after the last one.
- **The noise of the GPS is not a movement:** each position can be as far beyond the radius as its uncertainty says. If the tracker does not say how good its GPS fix was, that is `pos.uereM`, because no GPS is better than that. One position outside does not matter, and `alert.confirmFixes` in a row mean that the animal has moved.
- **There are no gaps:** after a silence longer than the lost threshold of the animal, the time starts again. The positions with an uncertainty over `alert.maxUncertaintyM`, those of the node database and those of the same tracker on another animal do not count.
- **It is far from the user:** more than `alert.immobile.minDistanceFromUserM`. An animal that rests next to the user is fine. With a distance of 0, the rule does not need to know where the user is. Otherwise, the rule pauses while nobody knows it.

A collar without a GPS fix repeats its last position. With the position flag TIMESTAMP the app sees that it is always the same fix, so the time does not count. Without that flag, as in a factory collar, the position looks new: the alert can be false, and the check before leaving (UJ-04) can be green. Provisioning the collar solves both.

The alert ends when the animal moves, or when the user is nearer than that distance, with the same hysteresis as the leash. It says since what time the animal is there, and not for how long (§13.4).

## 14. Interface and user experience

The map is the main screen and everything critical is one tap away from it. The bottom navigation has four destinations; the preparation features (offline maps, gateways, provisioning) live in "More", because they are used at home and not in the field.

### 14.1 Navigation map

```mermaid
flowchart TD
    START[Start] --> OB{Onboarding completed?}
    OB -- No --> ONB[Onboarding: welcome, permissions, gateway, animals, map]
    ONB --> MAP
    OB -- Yes --> MAP[Map]
    subgraph NAV[Bottom navigation]
        MAP
        SUBJ[Animals]
        OUT[Outings]
        MORE[More]
    end
    MAP --> DET[Animal sheet]
    SUBJ --> DET
    DET --> NAVI[Navigate to the animal]
    DET --> EDIT[Edit animal and assign collar]
    OUT --> CHK[Checklist] --> LIVE[Active outing on the map]
    OUT --> HIST[History and replay] --> EXPO[Export]
    MORE --> OFF[Offline maps] --> DL[Download region]
    MORE --> GW[Gateways]
    MORE --> ALR[Alert rules and log]
    MORE --> PLA[Zones and markers]
    MAP --> PLA
    ALR --> PLA
    MORE --> PROV[Node provisioning]
    MORE --> SHARE[Share group and backups]
    MORE --> SET[Settings and advanced mode]
    MORE --> DIAG[Diagnostics]
```

Each tab keeps its own screens and their state, and going back from any tab leads to the map. A published version only offers the tabs and entries whose screen exists; debug builds show "Coming soon" in the rest.

### 14.2 Screen catalogue

| Screen | Main content | Key actions | Requirements |
| --- | --- | --- | --- |
| Map | Map with animals, user and tracks; status bar; bottom sheet with the list of animals | Centre, fit all, follow, layers, start an outing or open the active one | RF-MAP-*, RF-CON-07 |
| Animal sheet | Photo, freshness state, age, distance, bearing, battery, signal, mini track | Navigate, request position, ring, search mode, share position | RF-GUI-*, RF-ACT-* |
| Navigate | Large arrow, distance, height difference, age, movement vector, signal meter | Request position, ring, mark as found | RF-GUI-01 to 03 |
| Animals | List with the state of each animal, filtered by group | Create, edit, open nodes, groups and archived animals | RF-ANI-* |
| Groups | Groups with the names of their animals | Add, edit, delete | RF-ANI-04 |
| Archived animals | Animals out of the map, with their history | Open, restore | RF-ANI-05 |
| Edit animal | Form: name, species, colour, icon, photo, notes, inherited parameters | Assign collar from the node list, archive, delete | RF-ANI-01 to 03, RF-ANI-05 |
| Nodes | Nodes heard in the mesh, with who wears them, when they were last heard and their battery | Filter, sort, open | RF-NOD-01 to 03 |
| Node | One node: who wears it, last position, and its technical sheet | Assign, take off, hide, see who can change it | RF-NOD-03, RF-NOD-04, RF-ANI-02 |
| Who can change a collar | Its owner, the nodes that it obeys and the free places | Ask the collar, add a node, remove one | RF-EXP-05 |
| Species | Catalogue of species with their icon and maximum speed | Add, edit, delete those that no animal uses | RF-ANI-01 |
| Outings | Active outing and list of previous outings | New outing, end the active one, view summary | RF-SAL-* |
| Checklist | Who goes; connection, freshness, battery, map and permissions with traffic lights; name and minutes before the start | Correct each item, start anyway | RF-SAL-01 |
| History | Tracks per animal with a time bar, and where each one was known to be at that moment | Play, speed, filter by animal and by time, export | RF-SAL-04, RF-EXP-01 |
| Offline maps | Regions with size and state; space used and free | Download, import, pause, update, rename, delete | RF-OFF-04 to 06 |
| Area of the map | Map with the marked area, and its size on the ground | Rectangle, screen or circle; go to where I am | RF-OFF-02 |
| Download a map | Name, sources, keys, zoom, estimated size and the limit that it exceeds | Start download, lower the detail, choose another area, add a source | RF-OFF-01, RF-OFF-02 |
| Another source | Form: name, address, kind, format, zoom, attribution, terms | Add | RF-OFF-01 |
| Gateways | Saved gateways and search | Connect, default, forget, add TCP or USB | RF-CON-* |
| Alerts | Rules by type and scope; log | Create, edit, enable, acknowledge | RF-ALR-* |
| Zones and markers | The zones, with their size, and the markers | Add, import zones from a file, save them all in a file, open | RF-ALR-05, RF-MAP-11 |
| Zone or marker | Map with a cross in its middle, over the form: circle or corners and radius, or icon of the marker; name | Go to where I am or to a marker, add and remove corners, delete if no alert uses it | RF-ALR-05, RF-MAP-11 |
| Measure a distance | Map with a cross in its middle, a line from the first point to it, the distance and the direction | Fix the first point, go to where I am or to a marker | RF-MAP-10 |
| Provisioning | Templates and wizard with diff view | Apply template, generate channel | RF-PRV-* |
| Share | Everything that goes to a file or comes from it | Share the group, join one, export positions, save a backup, restore one | RF-EXP-01 to 04 |
| Export positions | One animal or all those of an outing, and the kind of file | Save the file | RF-EXP-01 |
| Save a backup | With the history or without it, and an optional password | Save the file | RF-EXP-03 |
| Restore a backup | What the file has and what this phone loses | Open a file, restore | RF-EXP-03 |
| Settings | The sections of the settings, and the switch of the advanced mode | Open a section, advanced mode, protocol, usage profile, privacy, about | RF-CFG-01, RF-CFG-05 |
| What the app is used for | The usage profiles, and what each one changes, from which value to which one | Use it, undo it. The first time, decide later | RF-CFG-07 |
| Section of the settings | Each parameter with its value and its default value. Without the advanced mode, only the most used ones | Change, reset | RF-CFG-01 to 04, RF-CFG-06, RF-SIM-03 |
| Protocol | Each field of the protocol profile, with its default value, and whether it waits for the next start | Change, reset, save in a file, take from a file | RF-CFG-05 |
| Privacy | What the phone keeps, what leaves it, and what the full deletion does and does not | Choose how long it is kept, save a backup, delete everything | §15.3, RNF-PRIV-01, RNF-PRIV-02 |
| About | Version, disclaimer, trademark notice, terms of use, authors of the maps of the phone | Open the license, the works by others, the source code and the privacy | §15.4, RNF-LEGAL-01 |
| Works by others | Each library, font or group of icons with its version and its license | Read the license | RNF-LEGAL-01 |
| Diagnostics | Ways to the report, to the packets and to the range test, capture of what the node sends, hidden nodes | Capture, show a node again | RF-DIA-04, RF-NOD-03 |
| Packets | The last packets, with port, source, destination, size, SNR and RSSI | Filter by direction, kind and node | RF-DIA-01 |
| Report | All the text of the report: app, phone, node, changed settings, last failure, events and packets | Add the positions of the last day, save, send, open the page of the project | RF-DIA-02 |
| Range test | Of an outing, or of the last one: the farthest position, the signal at each distance with charts and a table, the map, and how to make a good test | Choose the collar and whose places the map shows | RF-DIA-03 |
| Outing summary | Map with coloured routes, card per animal and for the user, comparison, altitude and speed charts | Edit and trim, export GPX, share image, open the range test | RF-EST-01 to 07, 10, 11 |
| Animal activity | Totals per week, month and year, chart per period, list of outings and records | Change period, open outing | RF-EST-08, RF-EST-09 |

### 14.3 Map screen

- **Top bar:** connection chip (colour, icon and text), a chip with the duration of the active outing, or one to start an outing if there is none, and, in demo mode, the "Simulated data" banner.
- **Expandable bottom sheet:** when collapsed it shows the animal in the worst state. Each row has the animal's colour and icon, name, age, distance with a bearing arrow, and battery.
- **Floating buttons:** centre on me, fit all and layers, on the side of the dominant hand (configurable).
- **Layers:** a sheet with a switch for each layer (offline maps, relief, tracks, zones, markers, other nodes) and links to the zones and markers and to measure a distance. The choices are settings, so they persist. The other nodes are those that no animal wears and that were heard within `ui.nodesHeardWithinMin`; the gateway of the user is not among them. An alert does not depend on the layers: hiding a zone does not stop it.
- **Tap on a marker:** opens a card with the essentials and the Navigate button; a second tap, or the button of the card, opens the sheet. If the screen is small or the font is large, the card comes first: the floating buttons that do not fit (the most used go last) and, as a last resort, the animal in the worst state wait until it closes.
- **Overlapping positions:** when several markers coincide, they are grouped with a counter and expand when tapped.

**Animals, species and photos:**

- **Initial catalogue:** the app comes with dog, cat, horse, donkey, cow, sheep, goat and "other", from a resource. They are stored the first time, in the language that the app has then, and from that moment they belong to the user: what is deleted or renamed does not come back.
- **Photos:** the user chooses them with the system photo picker, which needs no permission. The app keeps its own copy, reduced to 1,024 px on its longest side and without metadata, because the metadata of a photo can say where the user lives. The copy goes away with the animal or when another photo replaces it.
- **Colours:** the form proposes a palette with enough contrast, and any other colour is possible. If it has less than 3:1 with the light or the dark map, the form warns and proposes the closest one that has it (RF-ANI-06). The colour samples of the form are real colours also in the night theme, because there the user is choosing them.
- **Archived animals:** archiving an animal takes its collar off, because otherwise the positions of whoever wears it next would go to an animal that nobody sees. Its positions and its groups stay, and restoring it brings it back without a collar.
- **Inherited parameters:** each one says if its value comes from the general settings or is only for that animal, and can go back to the general one.

**Coordinates:** the sheet of an animal has those of its last position, next to its age, in the format of the settings and with a button to copy them. Outside the area of UTM, which ends near the poles, they are in degrees.

**Settings:** their screens come from the same list of parameters as everything else, and a test fails if one of them is in no section. A number is written in the units of the user and says its range. Choosing the default value removes the choice of the user, so a later version of the app can improve it.

**Language:** the app can have another language than the phone (RF-CFG-04). Since Android 13, the system keeps it (`LocaleManager`), and it can also be changed in the settings of the phone: the last choice wins. Before, the app finds the texts and the dates in its own language and starts its screen again when it changes. The format of the hours, 12 or 24, is that of the phone (RF-CFG-02). A new language needs its texts and a line in `locales_config.xml`, without code.

### 14.4 Design for the outdoors

- **Themes:** light, dark, outdoor high contrast (light background, thick borders, contrast ≥ 7:1 on critical text) and night (dimmed red tones, so as not to lose night vision).
- **Large numbers:** distance, bearing and age in tabular figures of at least 20 sp in the sheet and 48 sp on the navigate screen.
- **Touch targets:** at least 48 dp, and 56 dp for critical actions, for use with gloves.
- **Haptic response** in remote actions and when commands are confirmed.
- **Relative and absolute time:** "2 min ago" always visible; the exact time on long press.
- **Plain language:** messages explain what is happening and what to do ("No signal from Luna for 6 min. Try climbing to a high point"), without radio jargon except in diagnostics.

### 14.5 States of each screen

Every screen defines four states: loading (skeleton, never a spinner on a blank screen), empty (explanation and main action), error (`AppError` message with a suggested action) and content. The screenshot tests cover the four states in the light, dark and high-contrast themes, and with the font at 200 %.

### 14.6 Search mode and activity screens

**Search mode.** It is the most important action when an animal gets lost, so it is one tap away from three places:

- **Animal sheet and navigate screen:** a large "Turn on search" button (56 dp) for that animal.
- **Map:** top bar menu with "Search for all".
- **Critical alert notification:** with `cmd.searchMode.autoOnCritical` set to "ask", the "Turn on search" quick action takes the place of "Request position", because Android shows three at most. It opens the map, which shows how the search goes. With "always", the alert turns on the search by itself. An alert about the battery never does either.

The first time, a bottom sheet explains the cost: new interval, estimated airtime, percentage of the duty cycle and estimated battery life of the collar. For a collar in a public channel the button is not there, and the screen says why (§9.8). While it is active, the map shows how long it will last, and the animal's row shows a banner with the interval, the remaining time, the state (pending, confirmed or out of sync) and the "Turn off" button.

**Outing summary** (opens when the outing ends, and from Outings):

- Map with each animal's route in its colour and the user's in grey; gaps are dashed.
- A card per animal: distance, moving time, average and maximum speed, elevation gain, maximum distance away and data quality badge.
- Comparison view as a table (animals in columns, metrics in rows), user included.
- On tapping a card: altitude and speed against time, with a synchronised cursor that marks the point on the map; splits per kilometre, or per mile with imperial units (C).
- Actions: edit (name, notes, trim with a time bar, exclude animal), export GPX per animal, share card as an image. The card shows only the shape of the routes until the user turns on the map, because an image can get to anybody. The image goes to a file that the user picks, and from there to other apps.

**Activity tab in the animal sheet:**

- Period selector (week, month, year) with totals: distance, moving time, elevation gain and number of outings.
- Bar chart of distance per week or per month.
- List of outings with a small drawing of the route and key figures. A map per row would be too heavy, and the drawing already tells one outing from another.
- Records with a link to the outing that holds them.
- Only the outings that have ended count. Those with little data count too, but the screen says how many they are, and marks a record that comes from one of them.

The charts use Vico, a chart library for Compose with an Apache-2.0 license, compatible with GPL-3.0.

## 15. Security, privacy, permissions and licenses

The app handles two pieces of sensitive data: the location (of the user and their animals) and the channel key, which gives access to that location to anyone who has it. Both are protected by default, and the app asks only for the essential permissions, at the moment they are needed and explaining why.

### 15.1 Android permissions

| Permission | When it is requested | What for | If denied |
| --- | --- | --- | --- |
| `BLUETOOTH_SCAN` (with `neverForLocation`) and `BLUETOOTH_CONNECT` (Android 12+) | When searching for or connecting a gateway | Discover and connect nodes over BLE | Only TCP, USB or demo mode |
| `BLUETOOTH` and `BLUETOOTH_ADMIN` (up to Android 11) | Same | Same on old versions | Same |
| `ACCESS_FINE_LOCATION`, with `ACCESS_COARSE_LOCATION` because Android 12+ requires both together | When the map shows animals for the first time | Own position, distances and virtual leash; on Android 11 or earlier, also to scan BLE | No own position; the virtual leash uses a reference marker |
| `POST_NOTIFICATIONS` (Android 13+) | When the first alert rule is created or an outing starts | Alerts and service notification | Only in-app alerts, with a permanent notice |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` and `FOREGROUND_SERVICE_LOCATION` (Android 14+) | Declared | Keep the connection and the own position during an outing | Not applicable |
| `RECEIVE_BOOT_COMPLETED` (provisional, ADR-011) | Declared | Go on with an active outing after restarting the phone | Not applicable |
| `ACCESS_LOCAL_NETWORK` (Android 17+; provisional, ADR-011) | When connecting to a node over Wi-Fi | Reach a node in the same network | Only BLE, USB or demo mode |
| `USE_FULL_SCREEN_INTENT` | When full-screen critical alerts are turned on | Critical alerts visible with the screen locked | Normal high-priority notification |
| `CAMERA` | When a group QR code is scanned | Read the QR code | Import the group from a file |
| `INTERNET` and `ACCESS_NETWORK_STATE` | Declared | Download maps and catalogues, and connect to a node over Wi-Fi | Not applicable |

Map downloads need no permission of their own: they are ordinary background jobs (ADR-012).

`ACCESS_BACKGROUND_LOCATION` is not requested: the own position in the background is obtained inside the location-type foreground service, started by the user. The battery optimisation exemption is not requested either: the app explains how to configure it and links to the settings, because some manufacturers close services aggressively.

### 15.2 Threats and mitigations

| Threat | Mitigation |
| --- | --- |
| Leak of the channel key through a QR code, a screenshot or a backup | Warnings when sharing; the QR screen blocks screenshots; optional password encryption of the package; secrets excluded from cloud backups |
| Impersonation of a collar (another node with the same name) | Animals are linked by node number and public key; if the public key of an assigned node changes, the app flags it and asks for confirmation (see below) |
| Malicious remote source catalogue | HTTPS only, schema validation, size limits, no executable code, allowed URL schemes (`https`) |
| Group package made to do harm, or damaged | Limits on its size, on what it takes once decompressed and on the work of its password; nothing changes before the user has reviewed it (ADR-014) |
| Backup in the wrong hands | Without a password it has no keys, and the app says what anyone could see. With one, everything is encrypted, and saving it requires the lock of the phone (ADR-015) |
| Another phone of the group that changes a collar | The collar only obeys its administrators. The app shows who they are, and says what a new one will be able to do (§9.9) |
| A cell of a CSV file that a spreadsheet would run as a formula, such as the name of a node of somebody else | What starts as a formula is written as text |
| Malformed PMTiles file or packet | Reader with bounds checks on every offset and size, tested with fuzzing |
| Intents from other apps | Only the main activity and the essential receivers are exported, with input validation |
| A stranger near a node, with the PIN of the factory | Each node that the app sets up has its own random PIN, stored as a secret, or no Bluetooth if it is a collar. The app warns about those that are open (§9.10, ADR-018) |
| Physical access to the unlocked phone | Viewing the PIN of a node, and viewing or exporting the channel key, requires system reauthentication (fingerprint or PIN). A phone without a lock does not show it. While it is on the screen, nobody can take a picture of it, and it disappears when the user leaves the app |
| Secrets in logs | Automatic masking and a test that verifies it (RNF-SEC-02) |

**When the key of a collar changes.** The app trusts the key that the node had when it was put on the animal, or the first one that it says afterwards. With any other key:

1. The animal is flagged on the map, in its list and in its form, and so is the node.
2. The new positions are stored without an animal, so the app keeps only the last one, as with the nodes of other people.
3. If the user confirms that it is still its collar, the new key becomes the trusted one and that last position goes to the animal. Otherwise the user takes the collar off.

A key that the user trusted before for the same node is not flagged again, because the gateway keeps the first key that it saw and repeats it in every handshake ([NodeInfo stores](https://meshtastic.org/docs/development/reference/node-info-stores/)). The key identifies a node only when it introduces itself: the positions travel encrypted with the key of the channel, which [does not prove who sends them](https://meshtastic.org/docs/about/overview/encryption/limitations/). A private channel is still the main protection.

### 15.3 Privacy

- **No analytics, no accounts, no servers of our own.** The only communication with the internet is the download of maps and of the catalogue, to URLs visible to the user.
- **Other people's nodes:** for unassigned nodes only the last known position is stored, with a short configurable retention, out of respect for third parties.
- **Exports and backups:** always through an explicit action of the user and with the system file picker. A backup has the positions of the animals and the track of the user in each outing, but never the positions of other people's nodes.
- **Android backups:** the backup rules exclude secrets and, by default, the position history.
- **Privacy screen** in the app that explains what is stored, where and how to delete it, with a full deletion button.
- **Full deletion:** after a question, the app asks Android to clear its data ([`clearApplicationUserData`](https://developer.android.com/reference/android/app/ActivityManager#clearApplicationUserData())), as "Clear storage" does in the settings of the phone. That covers the database, the settings, the secrets and their key, the photos, the maps, the scheduled work and the permissions, and it closes the app. The screen says before what it does not reach: the collars and the node, the files already saved or shared, and the Bluetooth pairing. It also warns if a collar can still be faster than usual, because nobody would give it back its own interval (§9.8), and it offers to save a backup.

### 15.4 Licenses and legal notices

- **App:** GPL-3.0, because it depends on the Meshtastic protocol models and SDK, published under that license. The source code is public.
- **Dependencies:** third-party licenses screen generated automatically at build time. [Licensee](https://github.com/cashapp/licensee) reads the licenses of the real dependencies of the app, with nothing from the network but the libraries themselves, so it also works in the builds of F-Droid. `check` fails if one of them has a license that is not in the list of those that go with GPL-3.0. The texts are in the app, with the names of the authors for the licenses that ask for them (BSD and MIT). Fonts, icons and data that are not libraries are in a short list of their own.
- **Trademark:** visible notice that the app is not official and is not affiliated with Meshtastic LLC, holder of the registered trademark "Meshtastic®". The app's name does not include "Meshtastic".
- **Maps:** attribution of each active source, that of OpenStreetMap under ODbL included. "About" lists those of the maps of the phone.
- **Disclaimer:** the app is an aid and does not guarantee locating an animal; it depends on the hardware, the radio coverage and the GPS. It is shown in the onboarding and in "About".
- **Terms of use (REV-21):** the app is for animals that belong to the user or are in their care, and not to follow people without their consent. The onboarding and "About" say so. It is a statement of purpose and not a condition of the license, because section 10 of the [GPL-3.0](https://www.gnu.org/licenses/gpl-3.0.html) does not allow further restrictions. No feature hides the app: it always has its icon and, in the background, its notification.

## 16. Test strategy and quality

Almost all of the app can be tested without hardware thanks to the mesh simulator, which implements the same port as the real transports. Hardware and field trips are reserved for what only they can validate: radio, GPS, battery and the behaviour of Android with the screen off.

### 16.1 Test pyramid

| Level | Tools | Scope | Target |
| --- | --- | --- | --- |
| Unit (JVM) | JUnit 5, Turbine, property-based tests | Domain, geodesy, state machines, alert engine, decoder, PMTiles reader and writer, catalogue | Coverage ≥ 80 % in domain and protocol |
| Contract | Reference files | Decode real packets captured from each hardware model; test PMTiles files | No regression when dependencies are updated |
| Fuzzing | Random generators or Jazzer | Packet decoder, PMTiles reader, group package import | 100,000 inputs without uncontrolled exceptions |
| Integration | Robolectric, in-memory Room, MockWebServer | Repositories, mesh adapter with the simulator, downloads with range requests | Complete data flows without a real Android |
| Interface | Compose UI Test, Roborazzi | Screen flows and screenshots of the four states in all the themes and with the font at 200 % | No unapproved screenshot differences |
| End to end | Emulator with the simulator | Demo onboarding, map, alert, navigate, end outing, export | Passes on each merge to the main branch |
| Hardware | T1000-E, T-Beam Supreme, Heltec V3 | Pairing, handshake, commands, provisioning, reconnection | Checklist before each version |
| Field | Real outings | Range, latency, battery, alerts with the screen off | Metrics of section 1.3 |

### 16.2 Mesh simulator

The simulator is a product in itself: the tests, the demo mode and daily development use it. It is deterministic (fixed seed) so that a failure can be reproduced.

```json
{
  "id": "lost-dog",
  "seed": 42,
  "timeScale": 1.0,
  "gateway": { "nodeNum": 1, "longName": "My gateway", "firmware": "2.7.0" },
  "user": { "start": [42.6955, 0.8520], "trajectory": { "type": "static" } },
  "nodes": [
    {
      "nodeNum": 1001,
      "longName": "Collar A",
      "role": "TRACKER",
      "positionIntervalSec": 60,
      "trajectory": { "type": "random_walk", "maxRadiusM": 400, "speedMps": 1.5 },
      "battery": { "startPct": 90, "drainPctPerHour": 4 },
      "events": [ { "atSec": 900, "type": "signal_loss", "durationSec": 600 } ]
    }
  ],
  "commandResponses": { "requestPosition": { "probability": 0.8, "delaySec": [5, 20] } }
}
```

Bundled scenarios: quiet walk, lost animal, draining battery, gateway disconnections, 100 animals, positions with a wrong time, and packets duplicated through several paths. It supports random, GeoJSON route and static trajectories, and events of signal loss, node reboot and public key change.

### 16.3 Field test plan

| Test | Procedure | Acceptance criterion |
| --- | --- | --- |
| Phone battery life | 8 h outing with two collars at 60 s and the screen off except for checks | Attributable consumption ≤ 15 % |
| Continuity | Compare the positions recorded by the collars with those received in the app | No position received by the gateway is missing from the database |
| Reconnection | Take the phone away from the gateway and come back | Reconnection < 30 s without intervention |
| Alerts with the screen off | Trigger the virtual leash and no signal | Notification in < 2 expected intervals, also on manufacturers with aggressive power saving |
| Guided search | A helper hides a collar 300 m away | It is located with the guidance and the buzzer |
| Range | Assisted range test in a valley and on a ridge | Report of SNR and RSSI against distance |

### 16.4 Device matrix

- **Android:** 8.0, 10, 12, 14 and the latest version available.
- **Manufacturers:** Google Pixel, Samsung and Xiaomi (the last one because of its aggressive management of background processes).
- **Nodes:** SenseCAP T1000-E (tracker), LilyGO T-Beam Supreme (gateway), Heltec V3 (repeater) and RAK4631.

### 16.5 Quality gates in continuous integration

A pull request is not merged if any of these checks fails:

1. Debug and release build.
2. Format (Spotless with ktlint), Detekt and Android Lint without errors.
3. Unit, integration and screenshot tests.
4. Kover coverage thresholds per module.
5. Custom Detekt rules: visible text outside resources, UUIDs or protocol literals outside the default profile, and use of `System.currentTimeMillis` or `Instant.now` outside the `Clock` adapter.
6. Check that the licenses of the dependencies are compatible with GPL-3.0.
7. End-to-end test in an emulator with the simulator (on the main branch and before each version).

On the main branch, Pitest also changes the code of `:core:geo` and `:core:domain` in small ways, and the tests have to notice at least 88 % and 72 % of the changes. A test that runs a line without checking what it does does not count. The domain has a lower minimum because Pitest also changes what the compiler writes for coroutines and for the classes of the files, which nobody can test, and because some of its use cases are tested from `:core:mesh-simulator` and from the features. The minimums only go up.

## 17. Delivery, continuous integration and operation

The project is developed in a public repository with trunk-based development, short branches, and merges only with the quality gates green. Versions are published on GitHub Releases and F-Droid; Google Play is optional.

### 17.1 Repository and workflow

- **Branches:** `main` always releasable; short working branches per task (`feat/`, `fix/`, `chore/`).
- **Commits:** Conventional Commits (`feat(map): ...`), which feed the automatic changelog.
- **Pull requests:** template with the requirement or task covered, screenshots if the interface changes, and the definition-of-done checklist.
- **Living documentation:** this SDD in `docs/SDD.md`, the decisions in `docs/adr/` and the plan in `docs/SPRINTS.md`.

### 17.2 Continuous integration workflows (GitHub Actions)

| Workflow | When | What it does |
| --- | --- | --- |
| `pr.yml` | Each pull request | Build, format, Detekt, Lint, unit and integration tests, screenshots, coverage and licenses |
| `main.yml` | Each merge to `main` | The above plus the tests in an emulator, two builds that have to be identical, the mutation tests and a development APK as an artifact |
| `phone.yml`, `reproducible.yml` | From `main.yml` and `release.yml`, and in a pull request that touches what they check | The instrumented and end-to-end tests; the build in two folders, compared byte by byte |
| `site.yml` | Each change of the user documentation | The website of `docs/user/`, published from `main` |
| `release.yml` | `v*` tag | Signed APK and AAB, SHA-256 checksums, changelog and publication on GitHub Releases |

### 17.3 Versioning and signing

- **SemVer:** `MAJOR.MINOR.PATCH`; `versionCode` = MAJOR × 10,000 + MINOR × 100 + PATCH.
- **Signing:** the release keystore lives in the repository secrets, never in the code.
- **Reproducible builds:** two builds of the same code give the same file, which continuous integration checks byte by byte. It makes publication on F-Droid easier.

### 17.4 Distribution

| Channel | Requirements |
| --- | --- |
| GitHub Releases | Signed APK with checksums |
| F-Droid | No proprietary dependencies (met by design: no Google Play Services) |
| Google Play (optional) | Declaration of foreground services of the connected device and location types, justification of the full-screen notification, and data safety form |

### 17.5 Observability without telemetry

- Structured log with levels in a local ring buffer. It is a file, and not a table, because it also has to say what happens to the database. It has the errors, and also how the connection goes, what happens to the orders and when there is an outing.
- The packets that go through the gateway are in the table `PACKET_LOG`, without what they say. It can lose some if there are too many at once, because the connection never waits for it.
- On a crash, a local report is saved, with the version of the app and where it failed. On the next start, the app offers to review it and share it by hand; it is never sent on its own.
- The diagnostics screen exports a report (logs, version, phone model, node firmware, settings that are not the default) with secrets masked, ready to attach to an issue. It is one text file, because the user has to be able to read it before they give it to anyone. It has the numbers of the nodes but no names, and the positions of the last day only if the user asks for them.

### 17.6 Delivery milestones

| Milestone | Sprints | Exit criterion |
| --- | --- | --- |
| v0.1 Internal alpha | 0 to 4 | Live map with the simulator and with a real gateway over BLE; configurable animals; complete persistence |
| v0.5 Closed beta | 5 to 8 | Offline maps, alerts, outings, guided search and remote actions; first field test passed |
| v1.0 Release | 9 to 11 | Provisioning, group sharing, accessibility and languages complete; all M and S requirements verified; metrics of section 1.3 met in the field |

The detail of each sprint, with tasks and acceptance criteria, is in `docs/SPRINTS.md`.

## 18. Risks, decisions and open questions

The greatest risk is not technical but one of trust: that the user believes they see an animal's current position when they see an old one. That is why age is a design principle (P4) and not an interface detail. The main technical risks are the aggressive process management of some manufacturers and the instability of Bluetooth on Android.

### 18.1 Risks

| Risk | Prob. | Impact | Mitigation |
| --- | --- | --- | --- |
| The user trusts an old position | Medium | High | Age always visible, freshness states, disclaimer |
| The phone manufacturer closes the background service | High | High | Foreground service with the correct type, settings guide per manufacturer, detection of gaps and warning to the user |
| Bluetooth instability (generic GATT errors) | High | Medium | Operation queue, retries with a delay, tests on the device matrix |
| The official SDK (version 0.x) changes its API | Medium | Medium | Isolated adapter, pinned version, our own alternative with the protocol models (ADR-001) |
| The terms or URLs of the map providers change | Medium | Medium | Updatable catalogue, policy per source, version resolution, file import |
| Channel congestion or duty cycle limit in areas with many nodes | Medium | Medium | Transmission budget, conservative defaults, warnings |
| Low GPS accuracy in forests or ravines | High | Medium | Uncertainty circle, fix quality, confirmation of alerts with several positions |
| Performance with millions of positions | Low | Medium | Indexes, track simplification, queries by time window, retention |
| Scope growth | Medium | Medium | MoSCoW priorities and milestones with exit criteria |

### 18.2 Architecture decision record

Each decision has its file in `docs/adr/` with context, options, decision and consequences.

| ADR | Decision | Discarded alternatives | Consequences |
| --- | --- | --- | --- |
| ADR-001 | Use the official protocol models and evaluate the [official Kotlin SDK](https://github.com/meshtastic/meshtastic-sdk) (BLE, TCP and serial; GPL-3.0) behind the `MeshGateway` port. A spike in sprint 0 checks whether the SDK admits custom transports, needed for the configurable protocol profile. If it does, its engine is used with our own transports; if not, our own engine on top of the official models. **Outcome: it does, so option A was accepted** | Reimplementing the models by hand; using the official app as an intermediate service | GPL-3.0 license; pinned version and deliberate updates |
| ADR-002 | MapLibre Native Android 11.7 or later | osmdroid (raster only), Mapsforge (its own format, limited styles), Google Maps (proprietary, incompatible with F-Droid) | Vector, own styles, local PMTiles, no proprietary dependencies |
| ADR-003 | Every offline region ends as a local PMTiles file | MapLibre's offline pack database | A single rendering path; the PMTiles extractor and writer have to be written |
| ADR-004 | Room as the source of truth; persist before showing | In-memory state with deferred persistence | Zero data loss; slight added latency, within the 1 s target |
| ADR-005 | Foreground service only during outings, while a collar goes back to its own interval, or if the user turns it on | Service always active | Less consumption; otherwise the connection depends on the app being in the foreground |
| ADR-006 | Hilt for dependency injection | Koin, manual injection | Compile-time checks; integration with WorkManager and services |
| ADR-007 | No Google Play Services | Google's fused location, ML Kit for QR | Compatible with F-Droid and phones without Google services; the system's `LocationManager` is used |
| ADR-008 | GPL-3.0 license | Permissive licenses | Required by the Meshtastic dependencies; public code |

Later decisions, such as ADR-009 (elevation source), ADR-010 (toolchain), ADR-011 (permissions to restart and for Wi-Fi nodes), ADR-014 (document of a group), ADR-016 (owner of a collar), ADR-017 (usage profiles), ADR-018 (Bluetooth of the nodes) and ADR-019 (copy of a collar), are listed in the [ADR index](adr/README.md).

### 18.3 Open questions

- [x] Does the official SDK admit injecting a custom transport? Yes. Resolved in the sprint 0 spike (ADR-001).
- [ ] Which elevation source is included by default, and with which license? Proposal in ADR-009.
- [x] Should the group package also be able to import channel URLs from the official Meshtastic app? Yes, the first private channel with its preset, without animals (ADR-014).
- [x] Final name of the app: PawTrace.
- [ ] Final identifier of the Android package. `org.pawtrace.app` is provisional.
- [ ] Is it published on Google Play? It implies reviewing permissions and declarations.
- [ ] Final default values of intervals and thresholds, after the field tests.
- [ ] Several gateways connected at once (for example, a portable repeater over TCP and the gateway over BLE): v1.0 or v2?

## 19. Appendices

### Appendix A. Configurable parameters and default values

These are initial design values: they are adjusted after the field tests. None of them may appear as a literal in business code; all are read from `SettingsRepository` (or from the protocol profile, section 9.6). Those marked "per animal" accept a value of their own for each animal.

| Scope | Key | Default | Range |
| --- | --- | --- | --- |
| General | `ui.units` | Metric | Metric, imperial |
| General | `ui.coordinateFormat` | Decimal | Decimal, DMS, UTM |
| General | `ui.theme` | System | System, light, dark, high contrast, night |
| General | `ui.language` | System | The languages of `locales_config.xml`: en, es |
| General | `ui.keepScreenOn` | No | Yes, no |
| General | `ui.dominantHand` | Right | Right, left |
| General | `ui.mapBase`, `ui.mapRelief`, `ui.mapTracks`, `ui.mapZones`, `ui.mapMarkers` | Yes | Yes, no |
| General | `ui.mapNodes` | No | Yes, no |
| Connection | `conn.scanTimeoutSec` | 15 | 5–60 |
| Connection | `conn.reconnect.minDelayMs` | 1,000 | 250–10,000 |
| Connection | `conn.reconnect.maxDelayMs` | 20,000 | 5,000–600,000 |
| Connection | `conn.reconnect.factor` | 2.0 | 1.1–4.0 |
| Connection | `conn.reconnect.jitter` | 0.2 | 0–0.5 |
| Connection | `conn.keepServiceOutsideOutings` | No | Yes, no |
| Freshness | `fresh.expectedIntervalSec` (per animal) | 60 | 10–86,400 |
| Freshness | `fresh.liveFactor` | 1.5 | 1.0–5.0 |
| Freshness | `fresh.staleAfterSec` (per animal) | 300 | 60–604,800 |
| Freshness | `fresh.lostAfterSec` (per animal) | 900 | 120–604,800 |
| Freshness | `fresh.tickSec` | 10 | 1–60 |
| Positions | `pos.timeSkewToleranceSec` | 600 | 30–3,600 |
| Positions | `pos.dedupWindowSec` | 300 | 30–3,600 |
| Positions | `pos.trackDurationMin` | 30 | 0–720 |
| Positions | `pos.trackSimplifyToleranceM` | 5 | 0–50 |
| Alerts | `alert.leash.distanceM` (per animal) | 300 | 20–20,000 |
| Alerts | `alert.leash.hysteresisPct` | 10 | 0–50 |
| Alerts | `alert.leash.criticalMultiplier` | 1.5 | 1.1–5.0 |
| Alerts | `alert.confirmFixes` | 2 | 1–10 |
| Alerts | `alert.maxUncertaintyM` | 100 | 10–1,000 |
| Alerts | `alert.lowBatteryPct` (per animal) | 20 | 5–50 |
| Alerts | `alert.lowBatteryHysteresisPct` | 5 | 0–20 |
| Alerts | `alert.unknownPaceSilenceSec` | 1,200 | 60–86,400 |
| Alerts | `alert.zone.radiusM` | 200 | 20–20,000 |
| Alerts | `alert.gatewayDisconnectedSec` | 120 | 10–3,600 |
| Alerts | `alert.snoozeSec` | 600 | 60–7,200 |
| Alerts | `alert.criticalRepeatSec` | 60 | 15–600 |
| Alerts | `alert.speed.thresholdKmh` | 15 | 3–100 |
| Alerts | `alert.speed.sustainedSec` | 60 | 10–3,600 |
| Alerts | `alert.criticalFullScreen` | No | Yes, no |
| Alerts | `alert.cooldownSec` | 300 | 0–3,600 |
| Alerts | `alert.userPositionMaxAgeSec` | 120 | 10–3,600 |
| Commands | `cmd.maxPerMinute` | 6 | 1–30 |
| Commands | `cmd.timeoutSec` | 60 | 10–600 |
| Commands | `cmd.searchMode.intervalSec` | 15 | 5–120 |
| Commands | `cmd.searchMode.maxDurationMin` | 30 | 5–240 |
| Maps | `maps.catalogUrl` | URL of the catalogue in the project's repository | HTTPS |
| Maps | `maps.maxStorageMb` | 4,096 | 256–262,144 |
| Maps | `maps.freeSpaceMarginMb` | 500 | 100–5,000 |
| Maps | `maps.downloadConcurrency` | 4 | 1–8 |
| Maps | `maps.defaultMaxZoom` | 14 | 8–16 |
| Maps | `maps.updateAfterDays` | 90 | 1–3,650 |
| Maps | `maps.overviewZoom` | 6 | 3–8 |
| Maps | `maps.defaultRadiusKm` | 10 | 1–100 |
| Maps | `maps.ownSourceMaxZoom` | 15 | 8–18 |
| Maps | `maps.typicalTileBytes` | 25,000 | 1,000–500,000 |
| Retention | `retention.positionsOutsideOutingsDays` | 30 | 1–3,650 |
| Retention | `retention.telemetryDays` | 30 | 1–3,650 |
| Retention | `retention.packetLogMax` | 10,000 | 1,000–100,000 |
| Retention | `retention.unassignedNodesHours` | 24 | 1–720 |
| Tracker template | `tpl.tracker.role` | `TRACKER` | Meshtastic roles |
| Tracker template | `tpl.tracker.positionBroadcastSecs` | 60 | 15–86,400 |
| Tracker template | `tpl.tracker.smartBroadcast` | No | Yes, no |
| Tracker template | `tpl.tracker.deviceTelemetrySecs` | 900 | 60–86,400 |
| Tracker template | `tpl.tracker.externalNotificationBell` | Yes, with buzzer | Yes, no |
| Tracker template | `tpl.tracker.positionPrecisionBits` | 32 (full) | 10–32 |
| Commands | `cmd.searchMode.autoOnCritical` | Ask | Never, ask, always |
| Commands | `cmd.outingMode.enabled` (per animal) | No | Yes, no |
| Commands | `cmd.outingMode.intervalSec` | 30 | 10–300 |
| Commands | `cmd.intervalRestoreRetrySec` | 60 | 10–600 |
| Commands | `cmd.intervalRestoreMaxRetries` | 5 | 1–20 |
| Activity | `stats.maxSpeedKmh` (per species) | 50 | 5–120 |
| Activity | `stats.maxUncertaintyM` | 50 | 5–500 |
| Activity | `stats.stationaryJitterM` | 10 | 0–100 |
| Activity | `stats.movingSpeedKmh` | 1.0 | 0.1–10 |
| Activity | `stats.gapFactor` | 3 | 1.5–20 |
| Activity | `stats.speedSmoothingFixes` | 3 | 1–10 |
| Activity | `stats.elevationHysteresisM` | 5 | 0–50 |
| Activity | `stats.userTrack.intervalSec` | 5 | 1–60 |
| Activity | `stats.userTrack.minDistanceM` | 5 | 0–100 |
| Activity | `stats.weekStartsOn` | Monday | Monday, Sunday |
| Tracker template | `tpl.tracker.gpsUpdateIntervalSecs` | 30 | 5–3,600 |
| Tracker template | `tpl.tracker.fields` | All | Which fields the template writes |
| Gateway template | `tpl.gateway.fields` | Role, both intervals, position flags | The same |
| Gateway template | `tpl.gateway.role` | `CLIENT` | Meshtastic roles |
| Gateway template | `tpl.gateway.positionBroadcastSecs` | 90 | 15–86,400 |
| Gateway template | `tpl.gateway.gpsUpdateIntervalSecs` | 30 | 5–3,600 |
| Gateway template | `tpl.gateway.positionFlags` | ALTITUDE, DOP, TIMESTAMP | Meshtastic position flags |
| Repeater template | `tpl.repeater.fields` | Role, both intervals, telemetry | Which fields the template writes |
| Repeater template | `tpl.repeater.role` | `ROUTER_LATE` | Meshtastic roles |
| Repeater template | `tpl.repeater.positionBroadcastSecs` | 43,200 | 15–86,400 |
| Repeater template | `tpl.repeater.gpsUpdateIntervalSecs` | 43,200 | 5–86,400 |
| Repeater template | `tpl.repeater.deviceTelemetrySecs` | 43,200 | 60–86,400 |
| Commands | `cmd.outingMode.gpsUpdateIntervalSec` | 15 | 5–300 |
| Commands | `cmd.searchMode.gpsUpdateIntervalSec` | 5 | 1–120 |
| Commands | `cmd.searchMode.explained` | No | Yes, no (the app has explained the cost) |
| Search | `search.batteryTrendMinHours` | 1 | 1–24 |
| Search | `search.batteryTrendMaxHours` | 12 | 2–72 |
| Search | `search.nearDistanceM` | 100 | 20–1,000 |
| Search | `search.silenceMin` | 5 | 1–60 |
| Search | `search.movementMinFixes` | 3 | 3–10 |
| Search | `search.signalPackets` | 3 | 2–10 |
| Search | `search.signalTrendDb` | 3 | 1–20 |
| Search | `search.signalWeakDbm` | −130 | −150 to −100 |
| Search | `search.signalStrongDbm` | −80 | −95 to −30 |
| Activity | `stats.elevationSource` | Automatic (elevation model if downloaded; otherwise GPS) | GPS, elevation model, automatic |
| Activity | `stats.elevationSmoothingFixes` | 5 | 1–15 |
| Activity | `stats.quality.goodCoveragePct` | 90 | 1–100 |
| Activity | `stats.quality.goodIntervalSec` | 30 | 1–3,600 |
| Activity | `stats.quality.poorCoveragePct` | 60 | 0–99 |
| Activity | `stats.quality.poorIntervalSec` | 300 | 2–86,400 |

### Appendix B. References

- [Meshtastic: client API (BLE, TCP, serial)](https://meshtastic.org/docs/development/device/client-api/)
- [Meshtastic: remote node administration](https://meshtastic.org/docs/configuration/remote-admin/)
- [Meshtastic: device configuration and roles](https://meshtastic.org/docs/configuration/radio/device/)
- [Meshtastic: position configuration](https://meshtastic.org/docs/configuration/radio/position/)
- [Meshtastic: encryption and PKC](https://meshtastic.org/docs/overview/encryption)
- [Official Meshtastic SDK for Kotlin Multiplatform](https://github.com/meshtastic/meshtastic-sdk)
- [Meshtastic protocol models for the JVM (GPL-3.0)](https://mvnrepository.com/artifact/org.meshtastic/protobufs-jvm)
- [MapLibre Native Android: PMTiles sources](https://maplibre.org/maplibre-native/android/examples/data/PMTiles/)
- [Protomaps: downloads and daily builds](https://docs.protomaps.com/basemaps/downloads)
- [Protomaps: building your own base map with Planetiler](https://docs.protomaps.com/basemaps/build)
- [OpenStreetMap: tile usage policy](https://wiki.openstreetmap.org/wiki/Tile_usage_policy)
- [Thunderforest: terms of use](https://www.thunderforest.com/terms/)

## 20. Design review v1.1 and decisions

The review finds 23 problems (5 critical, 8 high and 10 medium) and proposes 15 new features. The three most serious findings are: the specification confuses Meshtastic's privacy precision with GPS accuracy; the collars do not send altitude or GPS quality unless it is configured explicitly; and the freshness thresholds do not adapt to the interval profiles, which would cause false alarms. The decision on each point is in section 20.8, which takes precedence over sections 1 to 19.

### 20.1 Errors and contradictions

| ID | Severity | Section | Problem | Proposed correction |
| --- | --- | --- | --- | --- |
| REV-01 | Critical | §9.4, RF-MAP-05 | `precision_bits` does not measure the GPS error: it is a deliberate privacy truncation configured per channel. With full precision it says nothing about the real error | Uncertainty = DOP × configurable base error (`pos.uereM`) when the collar sends DOP; if `precision_bits` < 32, add the radius of the truncation; without data, show "unknown accuracy" |
| REV-02 | Critical | §9.4, §10.6, template | Altitude, DOP, satellites, speed and heading travel only if the collar includes them in `position.flags`. The recent firmware turns on some of them by default, but not the time of the fix. Without them there is no elevation gain, uncertainty or quality | The tracker template sets the flags ALTITUDE, DOP, SATINVIEW, SPEED, HEADING and TIMESTAMP; the airtime calculation includes the extra size; RF-PRV-05 warns if they are missing |
| REV-03 | Critical | §11.2, §13.1, Appendix A | The freshness and stale thresholds are absolute or depend on a static interval. With interval profiles (§9.8), or factory collars that broadcast every 15 min at rest, there would be false alarms; in search mode, thresholds that are too lax | Effective expected interval = that of the confirmed profile or, if the collar is not provisioned, the observed median; thresholds as multiples of that interval with an absolute minimum; validation that prevents a stale threshold below 2 intervals |
| REV-04 | High | §9.4, §10.3 | The positions that arrive in `node_info` during the handshake are old and have no packet ID; treated as just received, they would mark a lost animal as "live". Besides, the unique index with a null `packetId` does not deduplicate in SQLite | `source` field (radio, node database, simulated); those from the node database use the time of the fix and do not trigger or resolve alerts; deduplication by node, time and coordinates when there is no ID |
| REV-05 | High | RNF-BAT-02, ADR-007, RF-EST-04 | "Balanced accuracy" does not exist without Google Play Services, and the network provider does not work offline. Recording the user's own track every 5 s clashes with the battery budget | The system's fused provider on Android 12+ and GPS on earlier versions; own track by default every 10 s or 10 m; the gateway's GPS position as a low-consumption alternative; revalidate RNF-BAT-01 with the track on |
| REV-06 | High | §11.2 | The diagram goes to "Lost" when the virtual leash is exceeded, but the leash is a warning, not a critical alert | "Lost" only with a critical alert (leash × multiplier, or no signal beyond the lost threshold) or a manual mark |
| REV-07 | Medium | §9.6 | The handshake timeout is absolute; with hundreds of nodes in the area, the download of the node database can exceed it | Inactivity timeout (no data received) plus a generous maximum |
| REV-08 | Medium | RF-GUI-01 | The arrow does not correct the magnetic declination | Correct it with Android's geomagnetic model, available offline, and show the compass quality |
| REV-09 | Medium | §10, outings | It is not defined whether there can be several active outings, or what happens to the positions before the start | A single active outing; option to include the last minutes before the start |

### 20.2 Lack of detail

| ID | Severity | Problem | Proposal |
| --- | --- | --- | --- |
| REV-10 | Critical (security) | If the collar keeps the default Bluetooth PIN, anyone within a few metres of the dog can connect, read the channel key and reconfigure it | The template sets a random PIN stored in `SecretStore`, or disables the tracker's Bluetooth after provisioning it (remote administration only); the same for the gateway |
| REV-11 | High | Several users can change the interval of the same collar: two apps restoring "their" original value leave the collar inconsistent. Each collar admits only 3 admin keys | Collar owner role in the group package; conditional restoration (only if the current value is the one this app set); explicit management of the three admin key slots |
| REV-12 | High | The firmware may limit how often a node replies to position requests | Verify it in the hardware spike; reflect the limit in the interface and in the scheduler |
| REV-13 | High | If the private channel uses the same preset and frequency as the public mesh, it shares airtime with all the traffic in the area; if not, it loses its repeaters | Explicit decision during provisioning ("use the public mesh" or "isolated network"), with an explanation and a recommended option |
| REV-14 | Medium | Bundling the glyphs of every alphabet in the APK weighs tens of MB | Bundle Latin, Greek, Cyrillic, Hebrew and Arabic; the rest come from the fonts of the phone (ADR-002) |
| REV-15 | Medium | The elevation source is still undecided and blocks RF-OFF-07 and the model-based elevation gain | Decide source and license in sprint 0; meanwhile, import of the user's elevation PMTiles |
| REV-16 | Medium | The group package does not state which channel the positions use; with several channels, the app could read the wrong one | The group stores the name and hash of the channel; ingestion filters by channel |
| REV-17 | Medium | More than 50 ungrouped configurable parameters overwhelm the user | Usage profiles (hiking with dogs, livestock, rescue, hunting) that adjust intervals, thresholds and alerts at once; the detail, in advanced mode |

### 20.3 Future risks

| ID | Severity | Risk | Mitigation |
| --- | --- | --- | --- |
| REV-18 | Critical | Dependence on Protomaps' free storage: if thousands of users extract regions from its daily build, they may limit it or change the URL | Our own project mirror with a monthly build (object storage without egress cost, or sponsored); several URLs per source in order of preference; import always available |
| REV-19 | High | Android 12+ restricts starting foreground services from the background: recovery after process death, a reboot or an automatic app update in the middle of an outing may fail | Verify on Android 12, 14 and 15+; if it is not allowed, a "Tap to resume tracking" notification; recommend pausing automatic updates; record the gaps |
| REV-20 | High | The Meshtastic firmware evolves often (roles, flags, limits) | Published compatibility matrix; nightly tests against the latest version with the Meshtastic Linux daemon in simulated mode (verified in S4-T09); in-app warnings per version |
| REV-21 | Medium | Misuse to track people without consent | Terms of use; no feature that hides the app; clear documentation of the purpose |
| REV-22 | Medium | The real behaviour of the collar (buzzer, reception of commands between broadcasts, remote administration, battery life) is verified in sprint 8; if it fails, it invalidates earlier work | Hardware spike in sprint 0 |
| REV-23 | Medium | Sprints 6 (maps) and 10 (activity, diagnostics and settings) concentrate too much work | Split them (section 20.6) |

### 20.4 Proposed new features

| ID | Feature | Value | Priority |
| --- | --- | --- | --- |
| NF-01 | Community "lost" mode: the collar switches to Meshtastic's lost and found role, or sends its position with reduced precision over the public channel. Any Meshtastic user in the area sees that there is a lost animal | Very high in losses of hours or days | S, with a privacy notice |
| NF-02 | Alert for prolonged immobility far from the user: fallen collar, injured or trapped animal | High | M |
| NF-03 | Contour lines and terrain warning: the arrow shows a straight line, not a safe path | Safety of the user | M |
| NF-04 | Import a planned GPX route and download the map along its corridor | High | S |
| NF-05 | Predefined regions (massifs and parks) to download with one tap | Medium | C |
| NF-06 | Gateway status in the bar: battery, channel utilisation, and its GPS as a backup for the phone | High | M |
| NF-07 | Voice alerts with headphones ("Luna 350 metres away, to the north") | High, hands free | S |
| NF-08 | Wear OS watch app with arrow and vibration (move from v2 to v1.1) | High | S |
| NF-09 | Lost animal kit: poster with photo, chip and phone number, and a map of the last position and track for volunteers or emergency services | High | S |
| NF-10 | Copy of each collar's configuration, to restore it after a reset | Medium | S |
| NF-11 | Hardware registry as data (JSON): capabilities of each collar model (buzzer, GPS, battery curve) to adapt templates and estimates without publishing a version | Medium | S |
| NF-12 | Home screen widget and shortcut to start an outing or search mode | Medium | C |
| NF-13 | Layout that adapts to tablets and foldables | Low | C |
| NF-14 | Built-in offline help and hardware guide (mounting on a harness, range, battery) | High | M |
| NF-15 | GPS fix check for each collar in the checklist before the outing | High | M |

### 20.5 Quality, process and open source project

- **Project governance:** `CONTRIBUTING.md`, code of conduct, `SECURITY.md` with a vulnerability disclosure process, issue templates, and a versioning and support policy.
- **Supply chain:** Gradle dependency verification, automatic updates with Renovate, a CycloneDX SBOM per version, reproducible builds and documented custody of the signing key.
- **Translations** with Weblate (free for free software projects): Catalan, Basque, Galician, French, German, Italian and Portuguese.
- **Hardware bench** with a self-hosted runner and two nodes over USB for nightly tests.
- **Mutation testing** in the domain, to measure the quality of the tests and not only their coverage.
- **User documentation** on a static website and a **public privacy policy**, required by the stores even if no data is collected.
- **Beta channel** with field testers before each version.
- **Optional crash reports**, with explicit consent and to a project server; never enabled by default.

### 20.6 Proposed changes to the sprint plan

- **Sprint 0:** `[HUMAN]` hardware spike with T1000-E and T-Beam (buzzer on bell, reception of commands between broadcasts in the tracker role, limit of position replies, position flags, battery life per profile); decide the elevation source and the map mirror; project governance.
- **Sprint 6:** split into 6a (PMTiles reader, writer and extractor) and 6b (catalogue, styles and interface).
- **Sprint 10:** split into activity, and diagnostics plus settings.
- **New sprint for security and multiple users:** REV-10, REV-11 and NF-10.
- **User documentation** spread from sprint 3 onwards.

### 20.7 Recommended order

1. Before writing code: REV-01, REV-02, REV-03, REV-10 and REV-18, because they change the data model, the collar template and the operation of the maps.
2. The high-severity findings, in the sprint where the affected part is implemented.
3. The M features, in v1.0; the S ones, in v1.1; the C ones, on demand.

### 20.8 Approved decisions (2 November 2026)

All the REV corrections are approved except our own map mirror, and 5 of the 15 new features: NF-02, NF-06, NF-10, NF-11 and NF-15. **What is approved in this section takes precedence over whatever it modifies in sections 1 to 19.** The work plan that implements it is in `docs/SPRINTS.md`.

#### Status of each proposal

| Proposal | Decision | Note |
| --- | --- | --- |
| REV-01 to REV-17, REV-19 to REV-23 | Approved | As described in 20.1 to 20.3 |
| REV-18 | Approved with a different mitigation | No mirror of our own. Each source in the catalogue admits several URLs in order of preference; the catalogue can be updated without publishing a version; file import is always available and the documentation explains how to build your own PMTiles. The residual risk is accepted |
| NF-02, NF-06, NF-10, NF-11, NF-15 | Approved | New requirements in the next table |
| NF-01 (community lost mode), NF-09 (lost animal kit) | Discarded | n/a |
| NF-03, NF-04, NF-05, NF-07, NF-08, NF-12, NF-13, NF-14 | Not approved | Outside the current roadmap |
| 20.5 Quality and open source project | Approved with one change | No crash report server: the optional report is shared by hand (email or issue), consistent with "no servers of our own" |
| 20.6 Changes to the plan | Approved | Plan reorganised into 15 sprints (S0 to S14) |

**No Google Play Services (ADR-007, reaffirmed).** The REV-05 correction uses the fused location provider of Android itself (`LocationManager.FUSED_PROVIDER`, available on Android 12 and later), which is part of the system and not of Google Play Services; earlier versions use the GPS directly.

#### New requirements

| ID | Requirement | Prio | Acceptance criterion | Origin |
| --- | --- | --- | --- | --- |
| RF-ALR-11 | Prolonged immobility alert: the animal does not move beyond a radius for some time and is far from the user | M | Detects a fallen collar in the simulated scenario; an animal lying next to the user does not trigger it | NF-02 |
| RF-CON-11 | Gateway status visible: battery, channel utilisation, and its GPS as a backup for the user's position | M | The bar shows battery and channel utilisation; without GPS on the phone, the virtual leash uses the gateway's if it has one. A gateway with a fixed position does not count, because it does not go with the user | NF-06 |
| RF-PRV-06 | Copy of each collar's configuration and restoration after a reset | S | A reset collar recovers from the app everything that the app manages (ADR-019) | NF-10 |
| RF-PRV-07 | Hardware registry as data: capabilities of each model (buzzer, GPS, radio at rest, battery curve) | S | Adding a new model only requires editing the registry JSON | NF-11 |
| RF-SAL-06 | GPS fix check for each collar in the checklist before the outing | M | A collar without a fix appears in red with the time since its last valid fix | NF-15 |
| RF-PRV-08 | Bluetooth security of the nodes: random PIN stored as a secret, or Bluetooth disabled after provisioning | M | No provisioned node keeps the default PIN | REV-10 |
| RF-PRV-09 | Network mode chosen during provisioning: shared public mesh or isolated network | S | The choice is explained and applied to all the nodes of the group | REV-13 |
| RF-EXP-05 | Owner of each collar, conditional restoration and management of the three admin key slots | S | Two apps that turn search mode on and off in any order leave the collar at the right interval | REV-11 |
| RF-CFG-07 | Usage profiles (hiking with dogs, livestock, rescue, hunting) that adjust parameters at once | S | Choosing a profile changes the parameters listed in it and can be undone | REV-17 |

With these, the SDD has 110 functional requirements.

#### New or changed parameters

| Key | Default | Range | Change |
| --- | --- | --- | --- |
| `pos.uereM` | 5 | 1–50 | New (REV-01): GPS base error that multiplies the DOP |
| `fresh.staleAfterIntervals` (per animal) | 5 | 2–50 | New (REV-03): replaces `fresh.staleAfterSec` |
| `fresh.lostAfterIntervals` (per animal) | 15 | 3–200 | New (REV-03): replaces `fresh.lostAfterSec` |
| `fresh.minStaleAfterSec` | 60 | 15–3,600 | New (REV-03): absolute minimum |
| `fresh.minLostAfterSec` | 180 | 60–86,400 | New (REV-03): absolute minimum |
| `fresh.observedIntervalFixes` | 10 | 3–100 | New (REV-03): positions for the median in collars that are not provisioned |
| `stats.userTrack.intervalSec` | 10 | 1–60 | Changes from 5 to 10 (REV-05) |
| `stats.userTrack.minDistanceM` | 10 | 0–100 | Changes from 5 to 10 (REV-05) |
| `loc.useGatewayGps` | Automatic | Never, automatic, always | New (REV-05, NF-06): automatic uses the gateway's position when the phone has none, or to rest the GPS of the phone while its battery saver is on. Always prefers it. In both, the phone is used when the gateway has no position younger than `alert.userPositionMaxAgeSec` |
| `loc.mapIntervalSec` | 5 | 1–60 | New (REV-05): pace of the phone GPS with the map on screen |
| `loc.navigationIntervalSec` | 1 | 1–10 | New (REV-05): pace of the phone GPS while navigating to an animal |
| `demo.animalSource` | Undecided | Undecided, collars, simulator | New (RF-SIM-03): undecided shows the welcome screen; the simulator is the demo mode |
| `demo.scenario` | demo | A bundled scenario | New (RF-SIM-03): what the demo mode plays |
| `alert.immobile.radiusM` | 15 | 5–200 | New (NF-02) |
| `alert.immobile.durationMin` | 20 | 5–720 | New (NF-02) |
| `alert.immobile.minDistanceFromUserM` | 200 | 0–10,000 | New (NF-02) |
| `outing.includePreviousMin` | 0 | 0–60 | New (REV-09) |
| `prv.nodeBluetooth` | Random PIN | Random PIN, disabled | New (REV-10). Disabled is only for the collars, once they obey by radio (ADR-018) |
| `prv.networkMode` | Shared public mesh | Shared, isolated | New (REV-13) |
| `prv.sharedPreset` | LONG_FAST | Presets of Meshtastic | New (REV-13, ADR-013): that of the public mesh around |
| `prv.isolatedPreset` | MEDIUM_SLOW | Presets of Meshtastic | New (REV-13, ADR-013): different from that of the public mesh |
| `prv.checkTimeoutSec` | 180 | 30–900 | New (UJ-02): how long the app waits for a new collar after its restart, and then in the mesh |
| `ui.nodesHeardWithinMin` | 60 | 1–1,440 | New (RF-NOD-02): the N minutes of the filter "heard in the last N minutes" |
| `retention.commandLogDays` | 30 | 1–3,650 | New (section 10.4) |
| `retention.alertsDays` | 90 | 1–3,650 | New (section 10.4): for the alerts outside outings |
| `retention.eventLogMax` | 2,000 | 100–20,000 | New (RNF-OBS-01): how many events of the app stay in its log |
| `ui.replaySpeed` | 60 | 15–960 | New (RF-SAL-04): how many times faster than it was an outing is seen again. The app remembers the last one that the user chose |
| `ui.advancedSettings` | No | Yes, no | New (RF-CFG-05): whether the settings show every parameter, or only the most used ones |
| `ui.setupDone` | No | Written by the app | New (UJ-01): whether the user has gone through the first steps, or left them for later, so that the app does not ask again each time that it opens |
| `ui.usageProfile` | Custom | Hiking with dogs, livestock, rescue, hunting, custom | New (REV-17). Choosing one changes the settings of ADR-017 at once, after showing them. It becomes custom when the user changes any of them |
| `ui.usageProfileBefore` | Empty | Written by the app | New (REV-17): what the settings were before the last profile, to undo it |
| `tpl.tracker.positionFlags` | ALTITUDE, DOP, SATINVIEW, SPEED, HEADING, TIMESTAMP | Meshtastic position flags | New (REV-02) |
| Protocol profile: handshake timeout | 15 s without data and 180 s at most | 5–600 s | Replaces the absolute limit of 30 s (REV-07). See the SDK note in section 9.6 |

#### Redefined milestones

| Milestone | Sprints | Exit criterion |
| --- | --- | --- |
| v0.1 Internal alpha | S0 to S4 | As in 17.6, plus the gateway status visible, without real hardware |
| v0.5 Closed beta | S5 to S9 | As in 17.6, plus immobility and the GPS fix check, without the field test |
| v1.0 Release | S10 to S14 | As in 17.6, plus Bluetooth security, multiple users, activity, usage profiles and project governance, and all the tests with real hardware passed |

The owner decided on 2026-12-25 to test with real hardware only when v1.0 is ready. So the hardware spike (REV-22), the captures, the alerts with the screen off and the field tests of §16.3 are made together, with the build that is a candidate to be v1.0, and what they find is corrected before publishing it. The owner accepts the risk that REV-22 describes: something that the collar does in another way can change work that is already done. To keep that work small, what depends on the collar is tested against the real firmware on a computer, and what is not known of a model lives in the hardware registry and in the settings.
