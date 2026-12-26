# PawTrace

**Find your dog in the mountains when there is no coverage.**

PawTrace is a free Android app that shows the live position of dogs and other animals on an offline map. The animals wear small LoRa trackers, and their positions reach the phone over the [Meshtastic](https://meshtastic.org) mesh: no SIM card, no subscription, no internet, no server.

[![CI](https://github.com/Aksor9/pawtrace/actions/workflows/main.yml/badge.svg)](https://github.com/Aksor9/pawtrace/actions/workflows/main.yml)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
![Status: early development](https://img.shields.io/badge/status-early%20development-orange)

> [!NOTE]
> PawTrace is in early development: the demo mode, the offline maps, the alerts, the guided search and the setup of a collar work, and it connects to a node over Bluetooth or Wi-Fi, but nobody has tried it with real hardware yet, and there is no published version. The sprint plan in [`docs/SPRINTS.md`](docs/SPRINTS.md) shows what is done.

## How it works

```mermaid
flowchart LR
    A["Tracker on the dog<br/>(GPS + LoRa)"] -- LoRa mesh --> B["Your own node<br/>(gateway)"]
    B -- Bluetooth --> C["PawTrace on your phone"]
    C --> D["Offline map, alerts<br/>and guided search"]
```

You carry a LoRa node that receives the trackers and passes their packets to your phone over Bluetooth. The planned reference hardware is a SenseCAP T1000-E on each animal and a LilyGO T-Beam Supreme as the gateway.

## Demo mode

No radio yet? Build the app and choose "Try the demo mode": three simulated dogs walk with you in the Pyrenees, with a lost signal, an old position and a low battery on the way.

<p>
  <img src="docs/images/map.png" width="240" alt="Map of the Pyrenees with three dogs, their trails and the age of each position">
  <img src="docs/images/list.png" width="240" alt="List of the dogs with their distance, direction, age and battery">
  <img src="docs/images/map-dark.png" width="240" alt="The same map in the dark theme">
</p>

## Offline maps

Mark an area, see what it takes and download it before you leave: paths, streams and peaks from OpenStreetMap, and the relief of the mountains. The app takes only that area from a file as big as the world, and then draws it with no network at all. You can also [import your own maps](docs/user/offline-maps.md).

<p>
  <img src="docs/images/area.png" width="240" alt="A rectangle that marks an area of the Pyrenees on the map">
  <img src="docs/images/download.png" width="240" alt="Sources and detail of a download, with its exact size">
</p>

## Outings and alerts

Start an outing, lock the phone and put it in your pocket. The app looks first at everything that the outing needs, from the GPS of each collar to the map, and then it tells you if a dog goes too far, leaves a zone, stays without signal or does not move. You choose [what it watches](docs/user/alerts.md) and [the zones](docs/user/zones-and-markers.md).

<p>
  <img src="docs/images/outing.png" width="240" alt="List of what an outing needs, with a mark for each thing">
  <img src="docs/images/lost.png" width="240" alt="Map during an outing, with two dogs too far away marked as lost">
  <img src="docs/images/alerts.png" width="240" alt="An alert about a dog that is far away, with buttons to answer it">
</p>

## Guided search

An animal does not come back? Follow the arrow to its last position, ask its collar where it is now, make it ring, or let it report more often while you look for it. The app tells you before what that costs in battery and radio time, and at the end it brings the collar back to its own pace. See [how to look for an animal](docs/user/search.md).

<p>
  <img src="docs/images/navigate.png" width="240" alt="An arrow that points to a dog, with its distance, its direction and the age of its position">
  <img src="docs/images/animal.png" width="240" alt="Sheet of a dog, with its distance, its direction, the signal and the buttons to look for it">
  <img src="docs/images/search-question.png" width="240" alt="Question before a search, with what it costs in radio time and battery">
</p>

## Setup and sharing

[Prepare a new collar](docs/user/set-up-a-collar.md) without another app: see each setting before it changes, and know at the end that your node hears the collar and that the collar obeys. Then [share the group](docs/user/share-your-group.md) with whoever comes with you, export an outing, or [save a backup](docs/user/backups.md) in case you lose the phone.

<p>
  <img src="docs/images/collar-changes.png" width="240" alt="List of what changes in a collar, with the value that it has now and the new one">
  <img src="docs/images/collar-works.png" width="240" alt="End of the setup: the node hears the collar, the collar follows orders and says where it is">
  <img src="docs/images/export.png" width="240" alt="Choice of the animal and of the kind of file to export an outing">
</p>

## Features

Working today, with simulated data or with a node:

- Live map with trails, where every position shows its age and how reliable it is.
- Vector and terrain maps downloaded in advance and rendered with no network.
- Animals with their photo, colour and collar, in groups.
- Outings that go on with the screen off. Then, the route of each animal, its altitude and its speed, its records, and an image to share.
- Alerts for a virtual leash, zones, lost signal, low battery, speed and prolonged immobility.
- Guided search with an arrow, the distance and the signal strength.
- Remote commands that ask a collar for its position, make it ring or make it report more often for a while.
- Setup of a new collar and of a private channel, step by step and without another app.
- A group shared with another phone through a QR code or a file, so that both see the same animals.
- Activity of each animal: moving time, speed, climb, totals by week or month, and records.
- Outings exported to GPX, GeoJSON and CSV, and backups with an optional password.
- Spanish and English, and every screen checked for screen readers, large text and right-to-left scripts.

## Design principles

- **Offline first.** The network is used only to download maps and the map catalogue.
- **An old position never looks current.** Age and freshness are always visible.
- **Nothing is lost.** Each position is stored before it is shown.
- **Private by design.** No accounts, analytics or telemetry, and no Google Play Services.
- **Nothing hard-coded.** Animals, names, colours, intervals and even the protocol constants are configurable.

## Architecture

PawTrace is a multi-module Kotlin project with a hexagonal architecture. The domain is pure Kotlin and defines ports; Meshtastic, Room, MapLibre and the phone's sensors are adapters behind them. Automated tests enforce the module boundaries, so a forbidden dependency breaks the build.

| Area | Technology |
| --- | --- |
| Language and UI | Kotlin, coroutines, Jetpack Compose, Material 3 |
| Mesh | [Meshtastic SDK](https://github.com/meshtastic/meshtastic-sdk) behind our own port and transports |
| Maps | MapLibre Native with local PMTiles |
| Storage | Room, DataStore, Android Keystore |
| Quality | JUnit, Konsist, detekt with custom rules, ktlint, Android Lint, Kover |

- [Software design document](docs/SDD.md): requirements, protocol, data model and state machines
- [Architecture decision records](docs/adr/README.md)
- [Hardware registry](docs/hardware-registry.md): how to support another tracker
- [Compatibility](docs/COMPATIBILITY.md): the firmware versions that the app is tested with
- [Sprint plan](docs/SPRINTS.md)

## Build

You need JDK 21 and the Android SDK.

```bash
./gradlew assembleDebug   # build the app
./gradlew check           # formatting, static analysis, tests and coverage
```

See [CONTRIBUTING.md](CONTRIBUTING.md) before you open a pull request.

## Intended use

PawTrace is for locating **animals**, by the people responsible for them. Do not use it to track people. It is an aid and not a safety device: radio range depends on the terrain, and a position can be minutes old.

## License and trademarks

PawTrace is free software under the [GNU General Public License v3.0](LICENSE).

Meshtastic® is a registered trademark of Meshtastic LLC. PawTrace is an independent project, not affiliated with or endorsed by Meshtastic LLC.
