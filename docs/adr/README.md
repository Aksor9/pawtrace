# Architecture decision records

Each record states the context, the options, the decision and its consequences. An accepted record takes precedence over an ambiguous sentence in the [SDD](../SDD.md). To change a decision, add a new record that supersedes the old one.

| ADR | Decision | Status |
| --- | --- | --- |
| [001](0001-meshtastic-sdk.md) | Use the official Meshtastic SDK engine with our own transports | Accepted |
| [002](0002-maplibre.md) | Render maps with MapLibre Native | Accepted |
| [003](0003-pmtiles.md) | Store every offline region as a local PMTiles file | Accepted |
| [004](0004-room-source-of-truth.md) | Room is the source of truth, and we store before we show | Accepted |
| [005](0005-foreground-service.md) | Run the foreground service only during outings | Accepted |
| [006](0006-hilt.md) | Inject dependencies with Hilt | Accepted |
| [007](0007-no-google-play-services.md) | No Google Play Services | Accepted |
| [008](0008-gpl.md) | License under GPL-3.0 | Accepted |
| [009](0009-elevation-source.md) | Elevation source | Proposed |
| [010](0010-toolchain.md) | Use a detekt 2 pre-release and JUnit 6 | Proposed |
| [011](0011-restart-and-local-network-permissions.md) | Two more permissions, to restart and for Wi-Fi nodes | Proposed |
| [012](0012-map-downloads-as-ordinary-jobs.md) | Download maps in ordinary background jobs, without more permissions | Proposed |
| [013](0013-network-modes.md) | An isolated network uses another preset, because Europe has a single frequency | Proposed |
| [014](0014-group-document.md) | The document of a group, its password and its QR code | Proposed |
| [015](0015-backup-file.md) | The file of a backup, one document in each line | Proposed |
| [016](0016-collar-owner.md) | The owner of a collar, and what several phones can do with it | Accepted |
| [017](0017-usage-profiles.md) | The usage profiles and their values | Proposed |
| [018](0018-node-bluetooth.md) | Bluetooth security of the nodes | Proposed |
| [019](0019-collar-copy.md) | The copy of the configuration of a collar, and how it is restored | Proposed |
