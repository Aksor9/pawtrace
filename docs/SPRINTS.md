# PawTrace: sprint plan for Claude Code

This plan turns the SDD (`docs/SDD.md`) into 15 sprints (S0–S14) of small, verifiable tasks ordered by dependency. Each task cites the SDD sections and the requirements it covers. The plan includes the decisions approved in the v1.1 review (SDD §20.8), which take precedence over the SDD sections they modify. The tasks that apply them cite their code (REV-xx or NF-xx).

- **Milestones:** v0.1 alpha when S4 closes · v0.5 beta when S9 closes · v1.0 when S14 closes (SDD §20.8).
- **Status:** tick `[x]` on each criterion when it is met, and add `✅` to the title of a finished task. Do not delete tasks. If one is dropped, mark it `~~struck through~~` and explain why below it.
- **`[HUMAN]` tasks:** they need real hardware, a field trip or a decision from the owner. Claude Code prepares everything it can (scripts, checklists, templates), then stops and asks for the result.
- **Real hardware waits for v1.0.** The owner decided on 2026-12-25 to test the app with real nodes when v1.0 is ready, and not before. So S0-T09, S4-T07, S8-T06, S9-T05, S14-T04 and S14-T09 are done together, in that order, with the build that is a candidate to be v1.0. Until then they block nothing: a task that depends on one of them is done against the simulator and against the real firmware on a computer (`docs/COMPATIBILITY.md`), and says what the hardware has to confirm.
- **Off the roadmap** (SDD §20.8): community lost mode, our own map mirror, lost animal kit, contour lines, GPX route import, predefined regions, voice alerts, Wear OS, widget, tablet layout, built-in help. Do not implement them.

## Roadmap overview

| Sprint | Topic | Milestone |
| --- | --- | --- |
| S0 | Foundations, hardware spike and project governance | |
| S1 | Domain, geodesy, uncertainty and hardware registry | |
| S2 | Persistence, ingestion and simulator | |
| S3 | Live map with the simulator | |
| S4 | Real connection and gateway status | v0.1 |
| S5 | Animals and nodes | |
| S6 | Offline maps I: PMTiles | |
| S7 | Offline maps II: catalogue, styles and interface | |
| S8 | Alerts and outings | |
| S9 | Guided search and remote actions | v0.5 |
| S10 | Provisioning and sharing | |
| S11 | Security and multiple users | |
| S12 | Activity per animal | |
| S13 | History, diagnostics, settings and usage profiles | |
| S14 | Polish, quality and release | v1.0 |

## Traceability of the v1.1 review

| Code | Where it is implemented |
| --- | --- |
| REV-01 Uncertainty from DOP | S1-T07, S3-T03 |
| REV-02 Position flags | S0-T09 (verification), S9-T06 (airtime), S10-T01 (template) |
| REV-03 Effective expected interval | S1-T05, S8-T01 |
| REV-04 Node database positions | S2-T01, S2-T06 |
| REV-05 Location without Google, and battery | S3-T04, S4-T08, S12-T02 |
| REV-06 "Lost" state | S1-T05 |
| REV-07 Handshake inactivity timeout | S1-T04, S4-T02 |
| REV-08 Magnetic declination | S3-T04 |
| REV-09 One active outing | S8-T04 |
| REV-10 Bluetooth security | S0-T09 (verification), S11-T01 |
| REV-11 Multiple users and admin keys | S11-T02 |
| REV-12 Position reply limit | S0-T09, S9-T02 |
| REV-13 Shared or isolated mesh | S10-T02 |
| REV-14 Glyphs | S3-T02, S7-T03 |
| REV-15 Elevation source | S0-T10 |
| REV-16 Group channel | S2-T06, S10-T04 |
| REV-17 Usage profiles | S13-T06 |
| REV-18 Map sources with several URLs | S7-T01, S14-T11 |
| REV-19 Android restrictions | S4-T04 |
| REV-20 Firmware compatibility | S4-T09 |
| REV-21 Misuse | S13-T05 |
| REV-22 Early hardware spike | S0-T09 |
| REV-23 Sprint split | Structure of this plan |
| NF-02 Immobility | S8-T07 |
| NF-06 Gateway status | S4-T08 |
| NF-10 Collar configuration backup | S11-T03 |
| NF-11 Hardware registry | S1-T08, S9-T06, S10-T01 |
| NF-15 GPS fix before leaving | S8-T08 |
| §20.5 Open source project | S0-T11, S14-T07 to S14-T12 |

---

## How to work on each task

1. Read the whole task and the SDD sections it cites, including §20.8 if the task cites a REV or NF code. If something contradicts the SDD, the SDD wins (and §20.8 wins over the rest of the SDD). If the SDD is ambiguous, apply the "When in doubt" section of `CLAUDE.md`.
2. Check that its dependencies are marked ✅.
3. Write the domain tests first (or at least together with the code).
4. Implement in the stated module and respect the dependency rules.
5. Run `./gradlew check` (and the tests of the module) until everything passes.
6. Tick the criteria that are met in this file.
7. Make one commit per task: `feat(<module>): <summary> [S3-T02]`.

## Definition of done (applies to ALL tasks)

- [ ] It compiles and `./gradlew check` passes locally.
- [ ] New tests for the added logic, and the module's coverage does not drop below its threshold.
- [ ] No visible text outside `strings.xml` (es and en), and no parameter of Appendix A or of SDD §20.8 as a literal.
- [ ] No `TODO` without a ticket, and no commented-out code.
- [ ] KDoc on the new public API of `core` modules.
- [ ] If the task touches the UI: loading/empty/error/content states, accessibility (labels, 48 dp) and Roborazzi screenshots in light and dark themes.
- [ ] If the task changes a feature that the user sees (from S3 on): update the matching page in `docs/user/`.
- [ ] If it takes an architecture decision that was not planned: a new ADR in `docs/adr/`.

---

## S0: Foundations, hardware spike and project governance

**Goal:** a repository that compiles with all its modules empty, automated quality, ADR-001 decided, and the real behaviour of the collars verified before designing on top of it.
**Exit:** CI green with `./gradlew check`; ADR-001 closed; elevation source decided. The hardware spike waits for v1.0.

### S0-T01 · Multi-module Gradle project and `build-logic` ✅
- **SDD:** §8.2, §8.4 · **Requirements:** RNF-MAINT-01
- Create the project with `settings.gradle.kts`, the catalogue `gradle/libs.versions.toml` (latest stable versions; MapLibre Android ≥ 11.7), JDK 21 toolchain, `minSdk 26`, and `compileSdk`/`targetSdk` = latest stable API.
- Convention plugins in `:build-logic`: `pawtrace.android.application`, `pawtrace.android.library`, `pawtrace.android.feature` (library + Compose + Hilt + common UI dependencies), `pawtrace.android.compose`, `pawtrace.kotlin.jvm`, `pawtrace.hilt`, `pawtrace.room`, `pawtrace.test.jvm` (JUnit 5), `pawtrace.test.android`.
- **Acceptance:**
  - [x] `./gradlew assembleDebug` produces an APK that starts and shows an empty screen.
  - [x] No module `build.gradle.kts` repeats configuration that could live in a convention plugin.

### S0-T02 · Skeleton of all modules ✅
- **SDD:** §8.2 · **Depends on:** S0-T01
- Create the 28 modules of the §8.2 table with package `org.pawtrace.<module>` (see "Identifiers" in `CLAUDE.md`), each with a marker file and its convention plugin.
- Set up the allowed dependencies and add an architecture test (Konsist or ArchUnit) that fails if: a `feature` depends on another `feature`; `:core:domain`, `:core:model`, `:core:geo` or `:core:common` import `android.*`, MapLibre or Meshtastic types; any module depends on `com.google.android.gms`.
- **Acceptance:**
  - [x] The architecture test passes, and fails if a forbidden dependency is introduced (shown in the test itself with a negative case).

### S0-T03 · Quality: format, static analysis and coverage ✅
- **SDD:** §16.5 · **Requirements:** RNF-MAINT-02 · **Depends on:** S0-T02
- Spotless + ktlint, Detekt (config in `config/detekt/detekt.yml`), Android Lint (`warningsAsErrors` for the accessibility and hard-coded text rules), Kover with thresholds per module (80 % domain/protocol/geo, 60 % the rest).
- An aggregate `./gradlew check` task that runs all of the above and the tests.
- **Acceptance:**
  - [x] A badly formatted file or a hard-coded text in a `Text("…")` makes `check` fail.

### S0-T04 · Custom Detekt rules ✅
- **SDD:** §2.5 (P1), §16.5 · **Depends on:** S0-T03
- Module `:build-logic:detekt-rules` with three rules: `NoHardcodedUuid` (literal UUID outside `DefaultProtocolProfile`), `NoSystemTime` (`System.currentTimeMillis`, `Instant.now`, `Clock.System.now` outside the `Clock` adapter), `NoMagicSettings` (forbid numeric literals in `:core:domain` except 0, 1, -1 and constants in `Defaults`).
- **Acceptance:**
  - [x] Each rule has tests with one case that triggers it and one that does not.

### S0-T05 · Continuous integration ✅
- **SDD:** §17.2 · **Depends on:** S0-T03
- `.github/workflows/pr.yml` (check + tests + report artifact) and `main.yml` (the same; e2e is added in S14). Gradle cache. PR template with the definition-of-done checklist.
- **Acceptance:**
  - [x] A test PR runs the workflow and publishes the Detekt, Lint and Kover reports. ([PR 1](https://github.com/Aksor9/pawtrace/pull/1))

### S0-T06 · Repository documentation ✅
- **SDD:** §17.1, §18.2 · **Depends on:** S0-T01
- `README.md` (what it is, status, how to build, GPL-3.0 license, trademark notice, intended use: animals, not people), `LICENSE` (GPL-3.0), `docs/adr/0001…0008` from the §18.2 table (format: context, options, decision, consequences, status), `docs/adr/README.md` with the index, and `docs/user/README.md` as an empty index of the user documentation.
- **Acceptance:**
  - [x] The 8 ADRs exist; ADR-001 has status "Proposed" until S0-T07; ADR-007 records that the system's fused provider (`LocationManager.FUSED_PROVIDER`) is allowed because it is part of Android, not of Google Play Services.

### S0-T07 · ADR-001 spike: official Meshtastic SDK ✅
- **SDD:** §9, §18.2 (ADR-001), §18.3 · **Depends on:** S0-T02
- In a spike branch, try `org.meshtastic:sdk-core` (and its transports) from a JVM test:
  1. Does it expose a transport interface that we can implement (to inject UUIDs and frames from `ProtocolProfile`)?
  2. Does it give access to the raw `FromRadio`, or at least to every event that §9.4 needs (position with `precision_bits`, PDOP/HDOP, `rx_snr`, `rx_rssi`, `hop_start`/`hop_limit`, channel, `queueStatus`, admin responses with `session_passkey`)?
  3. Does it allow sending arbitrary `MeshPacket`s (port, `want_response`, `want_ack`) and `AdminMessage`s?
  4. Are the license, size and transitive dependencies (Ktor, SQLDelight…) acceptable and free of Google Play Services?
- Document the findings and the decision in ADR-001: **(A)** SDK engine with our own transports, or **(B)** our own engine on top of `org.meshtastic:protobufs` (Wire).
- **Acceptance:**
  - [x] ADR-001 has status "Accepted" with the chosen option and evidence (code fragments from the spike).
  - [x] If (B) is chosen, the S4 plan does not change; if (A) is chosen, note in S4-T02 which parts disappear.

### S0-T08 · `:core:common` ✅
- **SDD:** §8.5 · **Depends on:** S0-T02
- `AppResult<T>` (sealed: `Ok`, `Err`), `AppError` (sealed hierarchy with a stable `code: String`, an abstract `messageRes` as a key, `suggestedAction`), `Clock` (interface + `SystemClock` in the Android adapter, `FakeClock` in `:core:testing`), `DispatcherProvider`, `Logger` (interface with levels and secret masking; the ring buffer implementation comes in S13).
- **Acceptance:**
  - [x] Tests of `AppResult` (map, flatMap, recover) and of the masking (`Logger` never prints a value registered as a secret).

### S0-T09 · `[HUMAN]` Hardware spike with the collars
- **SDD:** §9.5, §9.8, §20.8 · **Origin:** REV-22, REV-02, REV-10, REV-12 · **Depends on:** S0-T01
- Claude Code prepares `docs/testing/hardware-spike.md` with the protocol, a results template and the commands of the official Meshtastic CLI needed for each test. The owner runs the tests with a SenseCAP T1000-E (collar) and a LilyGO T-Beam Supreme (gateway) and fills in the results.
- Tests, per model:
  1. Bell alert with a buzzer: does it sound when a message with the bell character arrives?
  2. `TRACKER` role: does it receive and apply remote admin commands between two position broadcasts? With which power saving settings?
  3. Position requests: does it always reply, or is there a rate limit? Which one?
  4. Position flags: with ALTITUDE, DOP, SATINVIEW, SPEED, HEADING and TIMESTAMP on, do all the fields arrive? Size of the resulting packet.
  5. Bluetooth: available modes (random PIN, fixed PIN, disabled) and how the node is administered in each one.
  6. Real battery life of the collar in the normal (60 s), outing (30 s) and search (15 s) profiles.
- **Acceptance:**
  - [ ] Results written down and turned into hardware registry data (S1-T08) and, if they contradict the SDD, into an ADR and a proposed correction.

### S0-T10 · `[HUMAN]` Elevation source
- **SDD:** §12.4, §20.2 · **Origin:** REV-15 · **Depends on:** none
- Claude Code researches and presents 2–3 elevation sources (format, license, download terms, coverage, size per region) in `docs/adr/0009-elevation-source.md` with status "Proposed". The owner chooses.
- **Acceptance:**
  - [ ] ADR-009 accepted with the chosen source, or with the decision to use only elevation PMTiles imported by the user.

### S0-T11 · Project governance and supply chain ✅
- **SDD:** §20.5 · **Depends on:** S0-T05
- `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md` (vulnerability disclosure process), issue templates (bug, proposal, new hardware), versioning and support policy in `docs/RELEASES.md`.
- Gradle dependency verification (`gradle/verification-metadata.xml`) and Renovate configured (grouped by ecosystem, no automatic merge of major dependencies).
- **Acceptance:**
  - [x] A dependency with an altered checksum makes the build fail in CI. (Altered checksum: checked locally. CI enforces the same verification: its first run failed on a checksum missing from the file.)

---

## S1: Domain, geodesy, uncertainty and hardware registry

**Goal:** domain model, settings, protocol profile and pure rules, without Android.
**Exit:** domain with ≥ 80 % coverage.

### S1-T01 · Domain model ✅
- **SDD:** §10, §3 · **Depends on:** S0-T08
- Value classes: `SubjectId`, `NodeNum`, `OutingId`, `GatewayId`, `RuleId`, `RegionId`. Types: `LatLonE7` (with conversion to degrees), `Subject`, `Species`, `SubjectGroup`, `Node`, `NodeAssignment`, `PositionFix` (with `source`: RADIO, NODEDB, SIMULATED; and channel), `Telemetry`, `Outing`, `AlertRule` (sealed by the types of §13.1, `IMMOBILE` included), `AlertEvent`, `Geofence`, `UserMarker`, `Gateway`, `GatewayTarget`, `MapSource` (with an ordered list of URLs), `OfflineRegion`.
- **Acceptance:**
  - [x] Validation in constructors (`require`) for ranges (latitude ±90, longitude ±180, ARGB colours, non-empty names).

### S1-T02 · `:core:geo` ✅
- **SDD:** §8.2 · **Requirements:** RF-MAP-09, RF-MAP-10, RF-ALR-05 · **Depends on:** S1-T01
- Distance (Vincenty or Karney, with haversine as fallback), initial bearing, destination point, WGS84↔UTM conversion (including the special zones of Norway/Svalbard), decimal and DMS formats, point in polygon (with holes), Douglas–Peucker simplification.
- **Acceptance:**
  - [x] Tests with published reference values (known distances, UTM coordinates of geodetic vertices) with an error < 0.5 % and < 1 m respectively.
  - [x] Property-based tests: `distance(a,b) == distance(b,a)`, `distance(a,a) == 0`, UTM round trip.

### S1-T03 · Settings: `AppSettings` and `Defaults` ✅
- **SDD:** Appendix A, §20.8 · **Requirements:** RF-CFG-01 · **Depends on:** S1-T01
- `AppSettings` with ALL the keys of Appendix A plus the new or changed ones of §20.8 (the replaced ones, such as `fresh.staleAfterSec`, do not exist); `Defaults` as the only source of default values; a declarative `SettingsSchema` (key, type, range, default value, scope, whether it accepts a value per animal) that will later generate the settings UI (S13-T03).
- Resolution per animal: `EffectiveSubjectSettings` combines the animal's value with the global one and states the origin.
- **Acceptance:**
  - [x] A test that walks the list of keys of Appendix A and §20.8 (in a test resource) and checks value and range in `SettingsSchema`.

### S1-T04 · Protocol profile ✅
- **SDD:** §9.6, §20.8 · **Requirements:** RF-CFG-05 · **Origin:** REV-07 · **Depends on:** S1-T01
- Serializable `ProtocolProfile` (kotlinx.serialization), a validator (UUID format, ranges), and `DefaultProtocolProfile` loaded from a resource JSON with the values of §9.6 (the ONLY place where the UUIDs appear). The handshake timeout is two fields: inactivity (15 s) and total maximum (180 s).
- **Note (ADR-001):** the SDK engine has its own fixed handshake timeouts. Decide in this task whether our two fields wrap the SDK from outside or leave the profile, and record it in the ADR.
- **Acceptance:**
  - [x] JSON round trip; invalid profiles return an `AppError` with the exact field.

### S1-T05 · Freshness with the effective expected interval ✅
- **SDD:** §11.2, §20.1, §20.8 · **Requirements:** RF-MAP-02 · **Origin:** REV-03, REV-06 · **Depends on:** S1-T03
- `EffectiveIntervalResolver`: expected interval = that of the collar's confirmed interval profile (§9.8; until S9 only the normal one exists); if the collar is not provisioned, the median of the last `fresh.observedIntervalFixes` observed intervals.
- `FreshnessCalculator` (pure function): stale threshold = max(`fresh.minStaleAfterSec`, `fresh.staleAfterIntervals` × effective interval); the lost threshold is analogous with `fresh.lostAfterIntervals` and `fresh.minLostAfterSec`. "Lost" only with an active critical alert or a manual mark (not when the leash is exceeded with warning severity).
- `FreshnessTicker` (Flow that emits every `fresh.tickSec`).
- **Acceptance:**
  - [x] Tests of all the transitions of §11.2 as corrected by REV-06, with `FakeClock`, approximate time included.
  - [x] A factory collar at rest (one broadcast every 15 min) does not become "Stale" while it keeps its pace; a collar in search mode (15 s) becomes "Delayed" in less than 1 min without signal.

### S1-T06 · Domain ports ✅
- **SDD:** §8.1, §9.1 · **Depends on:** S1-T01
- Interfaces: `MeshGateway`, `SubjectRepository`, `NodeRepository`, `PositionRepository`, `TelemetryRepository`, `OutingRepository`, `AlertRepository`, `SettingsRepository`, `SecretStore`, `LocationSource`, `HeadingSource`, `Notifier`, `MapRegionStore`, `MapSourceRegistry`, `HardwareRegistry`. Sealed `MeshEvent`.
- In-memory fakes of all of them in `:core:testing`.
- **Acceptance:**
  - [x] Each fake has a shared contract test that the real implementations will reuse later ("contract test" pattern).

### S1-T07 · Position uncertainty ✅
- **SDD:** §20.1 · **Requirements:** RF-MAP-05 · **Origin:** REV-01 · **Depends on:** S1-T02, S1-T03
- `PositionUncertainty` (pure function): if the packet carries DOP, radius = DOP × `pos.uereM`; if `precision_bits` < 32, add the radius of the privacy truncation; without data, the result is "unknown" (not an invented number).
- **Acceptance:**
  - [x] Tests with DOP present and absent, full and truncated precision, and combinations.
  - [x] No code uses `precision_bits` as an estimate of the GPS error.

### S1-T08 · Hardware registry ✅
- **SDD:** §20.8 · **Requirements:** RF-PRV-07 · **Origin:** NF-11 · **Depends on:** S1-T06
- Versioned JSON schema per model (Meshtastic `hwModel`): buzzer yes/no, radio listens between broadcasts with the tracker role yes/no, supported position flags, battery curve (voltage → %), battery capacity, known limit of position replies, supported Bluetooth modes. The registry ships in resources with the data of the S0-T09 spike; an unknown model gets conservative capabilities.
- **Acceptance:**
  - [x] Adding a test model only needs a JSON file (a test loads it without changing code).
  - [x] An invalid JSON is rejected with an error that names the field.

---

## S2: Persistence, ingestion and simulator

**Goal:** data that flows from the simulator to Room without losing anything.
**Exit:** simulator → Room integration test green; stress test of 10,000 packets without losses.

### S2-T01 · Room v1 ✅
- **SDD:** §10.1–§10.3, §10.5, §20.1 · **Origin:** REV-04 · **Depends on:** S1-T01
- Entities, DAOs, indexes and schema export to `core/database/schemas/`. WAL on. Converters for `Instant` and value classes.
- `POSITION_FIX` includes `source` and `channelIndex`/`channelHash`. Persistent deduplication with a unique index on (`nodeNum`, `dedupKey`). The key is the packet ID or, if there is none, the time of the fix and the coordinates. It replaces two partial indexes, which Room can not declare (in SQLite, `NULL`s do not collide in a unique index).
- Only the tables behind the ports of S1-T06. Each of the others (gateways, geofences, markers, protocol profiles, logs, activity) arrives with the task that uses it. The schema stays in version 1 until the first release.
- **Acceptance:**
  - [x] DAO tests with in-memory Room (Robolectric) for each query that the domain uses, including deduplication without `packetId`.

### S2-T02 · Repositories ✅
- **SDD:** §8.1, ADR-004 · **Requirements:** RNF-REL-01 · **Depends on:** S2-T01, S1-T06
- Implementations of the ports on top of Room. `PositionRepository.ingest(fix)` in one transaction: inserts the position (ignoring duplicates through the unique index), updates the node and returns whether it was new.
- **Acceptance:**
  - [x] The contract tests of S1-T06 pass.

### S2-T03 · DataStore and secrets ✅
- **SDD:** §15.2, §10.2 · **Requirements:** RNF-SEC-01 · **Depends on:** S1-T03
- `SettingsRepository` on DataStore (JSON serializer with version migration). `SecretStore` with an AES-GCM key in the Android Keystore; secrets are stored encrypted in their own file, excluded from backups (`data_extraction_rules.xml`).
- **Acceptance:**
  - [x] Instrumented round-trip test (or Robolectric with a simulated Keystore); backup rules checked in the manifest.

### S2-T04 · Mesh simulator ✅
- **SDD:** §16.2 · **Requirements:** RF-SIM-01, RF-SIM-02 · **Depends on:** S1-T06, S1-T02
- `:core:mesh-simulator`: JSON scenario parser, deterministic engine (seed), trajectories (`random_walk`, `geojson_route`, `static`), battery, events (`signal_loss`, `node_reboot`, `public_key_change`, `duplicate_paths`, `bad_time`, `collar_dropped`, `smart_broadcast`), replies to commands, time factor, node database positions in the handshake. Implements `MeshGateway`.
- **Acceptance:**
  - [x] Same scenario + same seed ⇒ same sequence of events (determinism test).

### S2-T05 · Bundled scenarios ✅
- **SDD:** §16.2 · **Depends on:** S2-T04
- `walk.json`, `lost-dog.json`, `battery-drain.json`, `gateway-flaps.json`, `herd-100.json`, `bad-time.json`, `duplicates.json`, `collar-dropped.json`, `factory-collar.json` (factory smart broadcast) in resources.
- **Acceptance:**
  - [x] Each scenario loads and produces events in a test.

### S2-T06 · Ingestion pipeline ✅
- **SDD:** §9.4, §11.3, §20.1 · **Requirements:** RF-NOD-01, RF-SAL-02 · **Origin:** REV-04, REV-16 · **Depends on:** S2-T02, S2-T04
- `IngestionPipeline` in `:core:domain`: sequential consumer of `MeshEvent`, validation, time normalisation (`pos.timeSkewToleranceSec`), windowed deduplication (`pos.dedupWindowSec`), resolution of the animal through the active assignment, persistence first.
- Positions with `source = NODEDB` (those that arrive in `node_info` during the handshake) use the time of the fix and never the time of reception, do not trigger or resolve alerts, and do not count as recent reception.
- Channel filter: only positions from the group channel are attributed to animals; the rest stay in diagnostics.
- **Acceptance:**
  - [x] Tests for each branch of the §11.3 diagram and for old node database positions (a lost animal does not appear "live" after a reconnection).

### S2-T07 · Ingestion stress test ✅
- **Requirements:** RNF-REL-01 · **Depends on:** S2-T06
- 10,000 simulator packets (with duplicates) at full speed.
- **Acceptance:**
  - [x] Number of unique positions in Room = number of unique positions generated.

---

## S3: Live map (with the simulator)

**Goal:** see animals moving on a map in demo mode.
**Exit:** end-to-end demo mode with visible freshness states.

### S3-T01 · Design system ✅
- **SDD:** §14.4 · **Requirements:** RF-CFG-03, RNF-A11Y-01..04 · **Depends on:** S0-T02
- Light, dark, high-contrast and night themes; typography with tabular figures; spacing tokens; components: `StatusChip`, `SubjectRow`, `BigNumber`, `FreshnessBadge`, `ActionButtonLarge` (≥ 56 dp), `EmptyState`, `ErrorState`, `SkeletonList`.
- **Acceptance:**
  - [x] Roborazzi screenshots of each component in the 4 themes and with the font at 200 %.

### S3-T02 · Map component ✅
- **SDD:** §12.6, §20.2 · **Requirements:** RF-MAP-12 · **Origin:** REV-14 · **Depends on:** S3-T01
- `:core:map-ui`: Compose wrapper of MapLibre's `MapView` with a correct lifecycle; an initial `StyleComposer` that generates a style without regions (neutral background + grid + scale) with glyphs and sprites from `asset://`. Only Latin, Greek and Cyrillic glyphs are bundled (compatible license, for example OFL).
- **Acceptance:**
  - [x] The map shows without network and without regions; there are no network requests (checked with a test interceptor or airplane mode in the emulator).
  - [x] The size of the bundled glyphs is documented in ADR-002.

### S3-T03 · Layers for animals, uncertainty, tracks and user ✅
- **SDD:** §11.2, §14.3 · **Requirements:** RF-MAP-01..05 · **Origin:** REV-01 · **Depends on:** S3-T02, S1-T05, S1-T07
- GeoJSON sources and layers with data-driven styling (animal colour, freshness → opacity, dashed outline, badge). Uncertainty circle from `PositionUncertainty`; without data, no circle is drawn and the card says "unknown accuracy". Clustering of overlapping markers. Track simplified with `pos.trackSimplifyToleranceM`.
- **Acceptance:**
  - The 60 fps with `herd-100.json` are measured in S4-T07, on a real phone: the emulators of CI and of cloud machines draw by software, so their figures say nothing.

### S3-T04 · Phone location and heading (without Google) ✅
- **SDD:** §8.2, ADR-007, §20.1 · **Requirements:** RF-MAP-03, RNF-BAT-02/03 · **Origin:** REV-05, REV-08 · **Depends on:** S1-T06
- `LocationSource` with `LocationManager`: the system's `FUSED_PROVIDER` on Android 12+ and `GPS_PROVIDER` on earlier versions, with `minTime` and `minDistance` adapted to the use (navigation, visible map, screen off). Never the network provider as a requirement.
- `HeadingSource` with the rotation vector sensor, magnetic declination correction with `GeomagneticField` (offline) and detection of a bad calibration.
- **Acceptance:**
  - [x] The sensors are released on leaving the screens that use them (test with a subscription log).
  - [x] Declination test with reference values of the geomagnetic model for two points.
  - [x] No class imports `com.google.android.gms` (architecture test of S0-T02).

### S3-T05 · Map screen ✅
- **SDD:** §14.3 · **Requirements:** RF-MAP-06, RF-MAP-07, RF-CON-07 · **Depends on:** S3-T03, S3-T04
- Status bar, bottom sheet with the sortable list, floating buttons, card when a marker is tapped. `MapViewModel` with `UiState`/`UiEvent`/`UiEffect`.
- **Acceptance:**
  - [x] UI tests: tapping a row centres the animal; the collapsed sheet shows the animal in the worst state.

### S3-T06 · Onboarding: demo path ✅
- **SDD:** UJ-01 · **Requirements:** RF-SIM-03 · **Depends on:** S3-T05, S2-T05
- Welcome, disclaimer (§15.4), "Try demo mode" button that starts the simulator; a global "Simulated data" banner.
- **Acceptance:**
  - [x] e2e test in the emulator: first start → demo → map with moving animals.

### S3-T07 · Main navigation ✅
- **SDD:** §14.1 · **Depends on:** S3-T05
- Bottom bar (Map, Animals, Outings, More) and typed routes in `:app`; screens not yet implemented show a "Coming soon" `EmptyState` (debug builds only).
- **Acceptance:**
  - [x] Navigation keeps the state of each tab.

---

## S4: Real connection and gateway status

**Goal:** a real gateway over BLE and TCP feeding the map.
**Exit:** **v0.1 internal alpha**.

### S4-T01 · BLE and TCP transports ✅
- **SDD:** §9.2, §9.6 · **Requirements:** RF-CON-01..03 · **Depends on:** S1-T04, S0-T07
- BLE: serialized GATT queue with a timeout per operation, MTU, `FromNum` notifications, `FromRadio` read loop, pairing, handling of status 133 (close, wait, retry). TCP: frames with the start bytes and length of the profile. Everything is parameterised by `ProtocolProfile`.
- **Acceptance:**
  - [x] Unit tests of the TCP frame (including split frames and garbage between frames) and of the GATT queue with a fake `BluetoothGatt`.

### S4-T02 · Protocol engine ✅
- **ADR-001 (option A):** the official SDK takes care of the handshake, the frame codec, the correlation of responses and the session keys. What remains here is the mapping to `MeshEvent`, the normalisation, the deduplication and the minimum firmware check.
- **SDD:** §9.3, §9.4, §20.8 · **Origin:** REV-07 · **Depends on:** S4-T01
- According to ADR-001: staged handshake, decoding of `FromRadio`, mapping to `MeshEvent`. The generated protocol types do not leave `:core:mesh`. Handshake timeout by inactivity and total maximum, within what the SDK allows.
- **Acceptance:**
  - [x] Contract tests with reference files in `core/mesh/src/test/resources/fixtures/` (generated with the simulator at first; S4-T07 adds real captures).
  - [x] A slow but continuous handshake (500 nodes) does not time out; one that stalls does.

### S4-T03 · `ConnectionManager` ✅
- **SDD:** §11.1 · **Requirements:** RF-CON-05..08 · **Depends on:** S4-T02
- Pure state machine + adapter; exponential backoff with `conn.reconnect.*`; system events (Bluetooth on/off, permissions) as inputs.
- **Acceptance:**
  - [x] Tests of all the transitions of §11.1, and that invalid ones are ignored and logged.

### S4-T04 · Foreground service and Android restrictions ✅
- **SDD:** §8.3, ADR-005, §15.1, §20.3 · **Requirements:** RF-CON-09, RF-SAL-05, RNF-REL-02 · **Origin:** REV-19 · **Depends on:** S4-T03
- `MeshForegroundService` with types `connectedDevice|location`, a persistent notification (channel `service_status`) with a summary, start/stop according to ADR-005, recovery after process death.
- Check on Android 12, 14 and the latest version which scenarios allow the service to restart from the background (process death, phone reboot, app update). Where it is not allowed: a "Tap to resume tracking" notification and a record of the data gap.
- Provisional, until the owner confirms it (ADR-011): `RECEIVE_BOOT_COMPLETED`, to go on after a phone reboot, and `ACCESS_LOCAL_NETWORK`, for the nodes over Wi-Fi on Android 17.
- **Acceptance:**
  - [x] Instrumented test: kill the process during a simulated session and check that it recovers in < 10 s or that the resume notification appears.
  - [x] Results per Android version documented in `docs/testing/android-background.md`.

### S4-T05 · Gateways screen ✅
- **SDD:** §14.2 · **Requirements:** RF-CON-01..05, RF-CON-10 · **Depends on:** S4-T03
- BLE scan, connection with PIN and specific messages, saved gateways, default one, manual TCP entry (host, port) and forget.
- **Acceptance:**
  - [x] UI tests with a fake `MeshGateway` for each typed error.

### S4-T06 · Onboarding: real path ✅
- **SDD:** UJ-01 · **Requirements:** RF-CON-08 · **Depends on:** S4-T05
- Permissions in context (§15.1), transport selection, connection, validation of region/firmware/channel with clear messages.
- **Acceptance:**
  - [x] Each denied permission leads to the explanation and degradation described in §15.1.

### S4-T07 · `[HUMAN]` Test with hardware and captures
- **SDD:** §16.1 · **Requirements:** RF-DIA-04 · **Depends on:** S4-T06
- Claude Code prepares: a capture mode in diagnostics that saves `FromRadio` to a file, without keys, names, texts or places, and a checklist in `docs/testing/hardware-checklist.md`. Both are ready.
- The owner connects a T-Beam Supreme (gateway) and a T1000-E, follows the checklist and provides the captures.
- **Acceptance:**
  - [ ] Captures added as fixtures (with channel keys removed) and contract tests green with them.
  - [ ] 60 fps on the phone of the owner with the demo scenario `herd-100` (RF-MAP-04, from S3-T03), measured as the checklist says. `dumpsys gfxinfo` does not count the frames of the map, which has a surface of its own.

### S4-T08 · Gateway status and backup GPS ✅
- **SDD:** §20.8 · **Requirements:** RF-CON-11 · **Origin:** NF-06, REV-05 · **Depends on:** S4-T03, S3-T05
- Status bar with the gateway's battery and channel utilisation (the gateway's own telemetry), with a low battery warning.
- If the gateway has GPS and `loc.useGatewayGps` allows it, its position backs up the user's (no GPS on the phone, or battery saver on), marked as such in the interface and in the virtual leash.
- **Acceptance:**
  - [x] Test with the simulator: without a phone position, the virtual leash uses the gateway's and says so. The place of the user and the distance to each animal are here. The alert that uses them arrives in S8-T01.

### S4-T09 · Firmware compatibility matrix ✅
- **SDD:** §9.7, §20.3 · **Origin:** REV-20 · **Depends on:** S4-T02
- `docs/COMPATIBILITY.md` with the firmware versions and models tested. Research whether the Meshtastic Linux daemon (`meshtasticd`) in simulated mode works for integration tests over TCP in CI; if it does, a nightly workflow `nightly-firmware.yml` against the latest published version; if not, document why in an ADR.
- The app warns if a node's firmware is newer than the last tested version or older than the minimum.
- **Acceptance:**
  - [x] Decision documented and, if applicable, nightly workflow green.

---

## S5: Animals and nodes

**Goal:** full management of animals, nodes and assignments.
**Exit:** 100 animals without degradation.

### S5-T01 · List and editing of animals ✅
- **SDD:** §14.2 · **Requirements:** RF-ANI-01, RF-ANI-03, RF-ANI-06 · **Depends on:** S3-T07, S2-T02
- Form with name, species (editable catalogue with initial species in resources), colour picker with a contrast check ≥ 3:1, icon set, photo (Photo Picker), notes, identification; inherited parameters that show their origin.
- **Acceptance:**
  - [x] Tests of validation and of value inheritance.

### S5-T02 · Nodes and assignment ✅
- **Requirements:** RF-NOD-01..03, RF-ANI-02 · **Depends on:** S5-T01
- Node list with filters, assign/reassign with history, hide other people's nodes, short retention of unassigned nodes (`retention.unassignedNodesHours`).
- **Acceptance:**
  - [x] Reassigning a collar does not change the `subjectId` of old positions.

### S5-T03 · Groups and archiving ✅
- **Requirements:** RF-ANI-04, RF-ANI-05 · **Depends on:** S5-T01
- **Acceptance:**
  - [x] An archived animal disappears from the map and stays in the history.

### S5-T04 · Public key pinning ✅
- **SDD:** §15.2 · **Depends on:** S5-T02
- If the public key of an assigned node changes, it is flagged, the user is warned, and confirmation is requested before positions are attributed to the animal again.
- **Acceptance:**
  - [x] Test with the simulator's `public_key_change` event.

### S5-T05 · Node technical sheet (C) ✅
- **Requirements:** RF-NOD-04 · **Depends on:** S5-T02, S1-T08
- Includes the capabilities of the model according to the hardware registry.

---

## S6: Offline maps I: PMTiles

**Goal:** read, write and extract PMTiles files in pure Kotlin.
**Exit:** extraction of a test region, resumable and validated.

### S6-T01 · PMTiles reader ✅
- **SDD:** §12.2 · **Depends on:** S0-T02
- Pure Kotlin in `:core:maps` (a subpackage without Android): v3 header, compressed directories, tile IDs (Hilbert curve), tile lookup; bounds check on every read.
- **Acceptance:**
  - [x] Tests with small reference PMTiles files in `src/test/resources`.
  - [x] Fuzzing: 100,000 inputs without uncontrolled exceptions (RNF-REL-03).

### S6-T02 · PMTiles writer ✅
- **Depends on:** S6-T01
- **Acceptance:**
  - [x] File written → read by our own reader and validated with `pmtiles verify` in CI (the workflow builds go-pmtiles from its source).

### S6-T03 · `PmtilesExtractor` ✅
- **SDD:** §12.2, §12.5, §11.5 · **Requirements:** RF-OFF-02..04 · **Depends on:** S6-T02
- HTTP ranges, exact size computed before downloading, grouping of contiguous ranges, concurrency `maps.downloadConcurrency`, progress journal to resume, write to a temporary file and atomic move.
- **Acceptance:**
  - [x] Tests with MockWebServer: cut half-way and resume; a server that does not accept ranges → clear `AppError`.

### S6-T04 · `XyzTileDownloader` ✅
- **Requirements:** RF-OFF-03 · **Depends on:** S6-T02
- Identifiable `User-Agent`, respect for the policy (maximum zoom, maximum bytes), limited concurrency, retries.
- **Acceptance:**
  - [x] It never exceeds the policy (a test tries to exceed it).

---

## S7: Offline maps II: catalogue, styles and interface

**Goal:** download, import and render regions without network.
**Exit:** a downloaded region visible in airplane mode.

### S7-T01 · Source catalogue with several URLs ✅
- **SDD:** §12.3, §12.4, §20.8 · **Requirements:** RF-OFF-01, RF-OFF-08 · **Origin:** REV-18 · **Depends on:** S6-T03
- Versioned schema with an ordered list of URLs per source (if the first fails or lacks the version, the next one is tried), bundled catalogue (only Protomaps active by default), update from `maps.catalogUrl`, user sources with explicit acceptance of terms, `versionResolver` `DATE_TEMPLATE`, API keys in `SecretStore`. No mirror run by the project.
- **Acceptance:**
  - [x] An invalid catalogue is rejected and the previous one is kept.
  - [x] Test with MockWebServer: the first URL returns an error and the download uses the second.

### S7-T02 · `RegionStore` and download worker ✅
- **SDD:** §11.5 · **Requirements:** RF-OFF-04, RF-OFF-06 · **Depends on:** S7-T01
- WorkManager with network and storage constraints, progress notification, states of §11.5, integrity check, quotas (`maps.maxStorageMb`, `maps.freeSpaceMarginMb`). Ordinary jobs, without new permissions (ADR-012).
- **Acceptance:**
  - [x] Tests of each transition of §11.5 with `WorkManagerTestInitHelper`.

### S7-T03 · Complete `StyleComposer` ✅
- **SDD:** §12.6, §20.2 · **Requirements:** RF-OFF-07, RF-OFF-09 · **Origin:** REV-14 · **Depends on:** S7-T02, S3-T02, S0-T10
- Style templates per `styleFamily` and theme, one source per active region with `pmtiles://file://`, activation by intersection with the view, a `raster-dem` relief layer declared in the JSON with the source chosen in ADR-009. The glyphs of alphabets not bundled in the APK come from the fonts of the phone, and the app draws the icons of the base map (ADR-002).
- **Acceptance:**
  - [x] Test in the emulator in airplane mode with a test region bundled in the test resources.

### S7-T04 · Offline map screens ✅
- **SDD:** UJ-03, §14.2 · **Requirements:** RF-OFF-02, RF-OFF-05, RF-OFF-06 · **Depends on:** S7-T03
- List with sizes, area selector (rectangle, current view, radius), zoom, estimate, import `.pmtiles` through SAF, update, delete, storage use.
- **Acceptance:**
  - [x] UI tests of the estimate and of the limit warnings.

---

## S8: Alerts and outings

**Goal:** reliable alerts, outings with a checklist, and detection of immobility.
**Exit:** alerts verified with the screen off.

### S8-T01 · Alert engine ✅
- **SDD:** §13.1–§13.3, §13.5, §20.1 · **Requirements:** RF-ALR-01..06, RF-ALR-08 · **Origin:** REV-03 · **Depends on:** S2-T06, S1-T05
- The virtual leash measures from `UserLocator` (S4-T08), and the alert says when the position is that of the gateway.
- Pure evaluation function; lifecycle of §13.2 (pending, hysteresis, cooldown, escalation); degraded inputs of §13.5. `STALE_POSITION` uses the thresholds of `FreshnessCalculator` (effective interval), never fixed seconds.
- **Acceptance:**
  - [x] Tests of each rule type and each transition with `FakeClock`; a position that oscillates around the threshold produces a single alert.
  - [x] The `factory-collar.json` scenario does not produce "no signal" alerts while the collar keeps its pace.

### S8-T02 · Notifications ✅
- **SDD:** §13.4 · **Requirements:** RF-ALR-07, RF-ALR-09, RF-ALR-10 · **Depends on:** S8-T01
- Channels per severity, repetition of critical ones, quick actions (Acknowledge, View on map, Request position), optional full screen, link to the channel settings.
- **Acceptance:**
  - [x] Robolectric tests of channel creation and of actions.

### S8-T03 · Alert screens ✅
- **Requirements:** RF-ALR-01..05, RF-ALR-09, RF-ALR-11 · **Depends on:** S8-T02
- Rule editor by type and scope (everyone, groups, animals), log, acknowledge, snooze (`alert.snoozeSec`), and the settings of the phone for the sound and the lock screen.
- The rules of geofences and of immobility get their form with their tasks (S8-T05 and S8-T07).

### S8-T04 · Outings ✅
- **SDD:** UJ-04, §11.4, §20.1 · **Requirements:** RF-SAL-01, RF-SAL-03, RF-SAL-05 · **Origin:** REV-09 · **Depends on:** S8-T01, S4-T04
- An outing remembers its gateway. Until then, if the process dies while the user is connected to another gateway than the default one, the app goes back to the default one (S4-T05).
- Lifecycle, checklist with traffic lights, start/end tied to the service, summary. Only one active outing at a time; on start, an option to include the last `outing.includePreviousMin` minutes.
- **Acceptance:**
  - [x] The checklist reflects the real state (tests with fakes for each item).
  - [x] A second outing cannot start while another is active.
- The summary has the distance and the maximum distance away of each animal. The rest of UJ-08 comes with S12. The export of UJ-04 comes with S10-T05.

### S8-T05 · Geofences ✅
- **SDD:** §12.6, §13.5, §13.6, §14.3 · **Requirements:** RF-ALR-05, RF-MAP-08, RF-MAP-11 · **Depends on:** S8-T03
- Drawing on the map and GeoJSON import; user markers as centre.
- The engine already evaluates geofences and a leash tied to a marker (S8-T01). This task stores both and gives them to it, with the marker that the leash uses when nobody knows where the user is (§13.5).
- Add the layers button of §14.3 to the map, which S3-T05 left out because there were no layers to choose yet.
- **Acceptance:**
  - [x] A zone can be a circle, a drawn polygon or an area of a GeoJSON file, and the alert engine uses it (tests).
  - [x] The choice of layers persists (test), and in a real map the zones are under the animals (instrumented test).
  - [x] A marker can be the centre of a zone and the reference of a leash; none of the two can be deleted while an alert uses it (tests).
- The export of the zones and of the markers (RF-MAP-11) comes with S10-T05.

### S8-T06 · `[HUMAN]` Alerts with the screen off
- **SDD:** §16.3 · **Depends on:** S8-T04
- Checklist in `docs/testing/field-alerts.md` for Pixel, Samsung and Xiaomi. It is ready, and it needs the nodes of S4-T07.
- **Acceptance:**
  - [ ] Results written down; failures turned into tasks.

### S8-T07 · Prolonged immobility alert ✅
- **SDD:** §13, §20.8 · **Requirements:** RF-ALR-11 · **Origin:** NF-02 · **Depends on:** S8-T01
- `IMMOBILE` rule: all the positions of the last `alert.immobile.durationMin` minutes within a radius of `alert.immobile.radiusM` (taking uncertainty into account) and the animal more than `alert.immobile.minDistanceFromUserM` from the user. Message: "Luna does not move. In the same place since 10:35. It is 1.2 km away. It may have lost its collar, or need help." It says the time and not how long, because a notification does not change (§13.4).
- The calculation is in §13.7. One wrong position alone does not count as a movement.
- The rules that look back (this one and the speed) now get all the positions of that time. Until now they only had the last 20, so a speed sustained for longer than that never gave an alert.
- **Acceptance:**
  - [x] It detects the `collar-dropped.json` scenario; an animal lying next to the user does not trigger it; GPS noise at rest does not prevent it.

### S8-T08 · GPS fix check before leaving ✅
- **SDD:** UJ-04, §20.8 · **Requirements:** RF-SAL-06 · **Origin:** NF-15 · **Depends on:** S8-T04, S1-T07
- In the checklist, each collar shows whether it has a valid GPS fix (recent position of acceptable quality) and the time since its last valid fix; without a fix, it is red with the suggestion "Leave the collar outdoors for a few minutes". A collar that has said nothing lately is red too, and the suggestion is to check that it is on.
- **Acceptance:**
  - [x] Tests with positions without a fix, with an old fix and with a recent fix.

---

## S9: Guided search and remote actions

**Goal:** find a lost animal.
**Exit:** **v0.5 closed beta**.

### S9-T01 · `CommandScheduler` ✅
- **SDD:** §9.5, §11.6 · **Requirements:** RF-ACT-04 · **Depends on:** S4-T02
- Token bucket (`cmd.maxPerMinute`), priorities, respect for `queueStatus`, observable states, `COMMAND_LOG`.
- **Acceptance:**
  - [x] Tests of each transition of §11.6 and of the budget block with an explanatory message.

### S9-T02 · Request position and ring ✅
- **Requirements:** RF-ACT-01, RF-ACT-02 · **Origin:** REV-12 · **Depends on:** S9-T01, S1-T08
- Adds the "Request position" button to the notifications of the alerts, which S8-T02 left out because every command goes through the scheduler.
- Respects the model's limit of position replies (hardware registry): the interface says when the user can ask again, and the scheduler does not retry before that. "Ring" is offered only if the model has a buzzer.
- It also builds the animal sheet (SDD §14.2), which is where the buttons are. The signal, the height difference and sharing the position arrive with S9-T04, and the search mode with S9-T06.

### S9-T03 · Remote administration and interval profiles ✅
- **SDD:** §9.5, §9.8 · **Requirements:** RF-ACT-03 · **Depends on:** S9-T01
- Read with the session key and write `position_broadcast_secs` and `gps_update_interval` together.
- Only for collars with a private main channel. In the public one the recent firmware goes to one hour when the collar restarts (S4-T09, §9.8).
- State machine of §9.8 (`Normal`, `Outing`, `Search`, `Restoring`, `OutOfSync`) in `:core:domain`, persisted in `TRACKER_INTERVAL_STATE` (Room migration). The confirmed profile feeds `EffectiveIntervalResolver` (S1-T05).
- Before changing, read and store the collar's real interval; confirmation through the admin response or the pace of the positions; resend queue for when the collar is heard again; retries every `cmd.intervalRestoreRetrySec`.
- Automatic restoration on marking as found or after `cmd.searchMode.maxDurationMin`.
- **Acceptance:**
  - [x] Tests of all the transitions of §9.8 with the simulator (including a collar out of range during restoration).
  - [x] If the restoration fails, it is retried and the user is told; the collar never stays in a fast profile without the user knowing.

### S9-T04 · Navigate screen ✅
- **SDD:** UJ-05, §14.4 · **Requirements:** RF-GUI-01..05 · **Depends on:** S9-T02, S3-T04
- Large arrow (geographic bearing corrected for declination), distance, height difference, age, movement vector, signal meter with trend, suggestions, mark as found, share position (decimal + UTM + `geo:`).
- **Acceptance:**
  - [x] Screenshots in the 4 themes; test that the arrow freezes when the compass is not calibrated.

### S9-T05 · `[HUMAN]` Field test 1
- **SDD:** §16.3, §9.8 · **Depends on:** S9-T07
- Claude Code generates `docs/testing/field-test-1.md` with the protocol of §16.3 and a results template.
- It includes the real battery life in the normal, outing and search profiles (to update the hardware registry) and the immobility alert with a collar left on the ground.
- The [protocol](testing/field-test-1.md) is ready. It waits for the collars, and for S4-T07 and S8-T06.

### S9-T06 · Search mode in the interface ✅
- **SDD:** §14.6, §9.8, §20.1 · **Requirements:** RF-ACT-05, RF-ACT-06 · **Origin:** REV-02, NF-11 · **Depends on:** S9-T03, S9-T04
- Button in the animal sheet and in navigate, "Search for all" on the map, action in the critical notification, status banner with interval, remaining time and state, and a "Turn off" button.
- Cost sheet: airtime per packet computed with the LoRa formula, the parameters of the active preset and the real packet size with the configured position flags; duty cycle percentage; estimated battery life from the battery trend and the curve of the hardware registry.
- Automatic activation according to `cmd.searchMode.autoOnCritical` (never, ask, always).
- The reference values of the airtime come from the function of the driver that Semtech publishes, instead of its calculator, so that anyone can generate them again. The size of a position is compared with the one that the protocol library encodes.
- **Acceptance:**
  - [x] Unit tests of the airtime calculation against reference values of the Semtech calculator for several presets and sizes.
  - [x] UI tests of the three entry points and of the pending, confirmed and out-of-sync states.

### S9-T07 · Outing mode ✅
- **SDD:** §9.8 · **Requirements:** RF-ACT-07 · **Depends on:** S9-T03, S8-T04
- Option per animal (`cmd.outingMode.enabled`); when the outing starts the collar goes to the Outing profile, and when it ends it is restored; search has priority and, when it ends, goes back to Outing if the outing is still active.
- The connection goes on in the background until the collars have their own intervals again, also after the end of the outing (ADR-005).
- **Acceptance:**
  - [x] Tests of the interaction outing + search + end of outing in every possible order.

---

## S10: Provisioning and sharing

**Goal:** configure collars and share the group without other apps.

### S10-T01 · Configuration templates ✅
- **SDD:** §9.5, Appendix A, §20.8 · **Requirements:** RF-PRV-01, RF-PRV-02, RF-PRV-07 · **Origin:** REV-02, NF-11 · **Depends on:** S9-T03, S1-T08
- The gateway has a template too. By default it says where it is every 15 minutes or after 100 metres, so when the user rests its position is soon too old to replace that of the phone (S4-T08): the template sets a faster pace.
- Template model (only the fields that change), editor, diff view, local transactional write (begin and commit edit). The tracker template includes `tpl.tracker.positionFlags` and adapts to the capabilities of the model according to the hardware registry (for example, without a buzzer it does not enable the bell alert).
- **Acceptance:**
  - [x] Tests of the template applied to two models with different capabilities.

### S10-T02 · Provisioning wizard ✅
- **SDD:** UJ-02, §20.2 · **Requirements:** RF-PRV-03, RF-PRV-05, RF-PRV-09 · **Origin:** REV-13 · **Depends on:** S10-T01, S10-T03 (both network modes need the private channel)
- Direct connection to the collar, tracker template, the gateway's admin key, reconnection and check on the mesh, guided diagnosis if it does not appear.
- Choice of network mode (`prv.networkMode`): shared public mesh (more repeaters, more traffic) or isolated network (less traffic, no public repeaters), explained in plain language and applied to all the nodes of the group. Both use a private main channel (§9.8). The shared mode also sets the frequency slot, because a channel with another name would move to another one.
- RF-PRV-05 also warns if a collar lacks position flags, or if its main channel is public.
- It gives the gateway and the collar the key of each other (`add_contact`). Without it, the first order can fail for ten minutes, until they introduce themselves through the mesh (S9-T03).
- **Acceptance:**
  - [x] Tests of the wizard with the simulator in both network modes.
  - [x] With the real firmware, a new node gets everything in one write, and a collar obeys as soon as it is set up.
  - [x] Before an outing, the app says if a collar lacks details in its positions.
- Notes: the isolated mode also changes the preset, because `EU_868` has a single frequency slot ([ADR-013](adr/0013-network-modes.md), proposed). The two new presets are settings. A node without a region can be set up too, so nobody needs the Meshtastic app for it.

### S10-T03 · Private channel ✅
- **Requirements:** RF-PRV-04 · **Depends on:** S10-T01
- Done before S10-T02, which needs it.
- It is not optional for the interval profiles: without it the collars can not report every minute (§9.8). Set `position_precision` to 32 in this channel and to 0 in the others.
- 256-bit PSK with `SecureRandom`; reauthentication to view or export the key.
- **Acceptance:**
  - [x] The key has 256 random bits and never appears in the logs.
  - [x] Every template writes the channel of the group in the node, with its whole position there and none in the other channels.
  - [x] Only the owner of the phone sees the key, and nobody can take a picture of it.

### S10-T04 · Group package and QR ✅
- **SDD:** UJ-06, §15.2, §20.2 · **Requirements:** RF-EXP-02, RF-EXP-04, RNF-SEC-04 · **Origin:** REV-16 · **Depends on:** S10-T03
- Versioned JSON schema (includes the name and hash of the group channel), optional encryption (AES-GCM + slow KDF), QR with `FLAG_SECURE`, reading with CameraX + ZXing, import with a prior review. Also evaluate importing channel URLs from the official app (open question §18.3).
- **Acceptance:**
  - [x] A document made by another program with the same rules opens, with and without a password.
  - [x] What one phone shares, another one reviews and imports, and both have the same channel and animals.
  - [x] The user sees which channel and which collar would be replaced, and nothing changes before the confirmation.
  - [x] Only the owner of the phone shows the code, and nobody can take a picture of it.
  - [x] The positions of other channels do not go to an animal once the gateway has the channel of the group (REV-16).
- Notes: the format, the encryption and the room of a code are in [ADR-014](adr/0014-group-document.md), proposed. The app also reads the channels that the official apps share.

### S10-T05 · Backups and exports ✅
- **Requirements:** RF-EXP-01, RF-EXP-03 · **Depends on:** S2-T02
- GPX 1.1, GeoJSON, CSV and configuration backup, all through SAF. The zones and the markers of the user are exported too (RF-MAP-11).
- **Acceptance:**
  - [x] GPX validated against the official XSD in the tests.
  - [x] What one phone saves, another one restores, and both have the same animals, gateways, rules and map sources, with the history or without it (RF-EXP-03).
  - [x] Without a password, the backup has no keys, and with one only the owner of the phone can save it.
  - [x] A file that was cut or changed is not restored, and nothing changes before the confirmation.
- Notes: the format of the backup is in [ADR-015](adr/0015-backup-file.md), proposed. The photos of the animals are not in it.

---

## S11: Security and multiple users

**Goal:** nobody else can touch the collars, and several companions can coexist without conflicts.

### S11-T01 · Bluetooth security of the nodes ✅
- **SDD:** §15.2, §20.2 · **Requirements:** RF-PRV-08 · **Origin:** REV-10 · **Depends on:** S10-T02, S0-T09
- Provisioning applies `prv.nodeBluetooth`: a random PIN stored in `SecretStore` (the app uses it to reconnect) or Bluetooth disabled after provisioning (remote administration only). The same for the gateway. A validator warns about group nodes with the default PIN.
- **Acceptance:**
  - [x] No node provisioned in the tests keeps the default PIN; the PIN never appears in logs.
- **Notes:** the decisions are in ADR-018 (proposed). The orders by radio are also tested between two nodes that run the real firmware. The pairing is in the test with real nodes (S4-T07).

### S11-T02 · Collar owner and admin keys ✅
- **SDD:** §9.8, §9.9, §20.2 · **Requirements:** RF-EXP-05 · **Origin:** REV-11 · **Depends on:** S10-T04, S9-T03
- The group package states the owner of each collar. Conditional restoration: an app restores the interval only if the collar's current value is the one that the app itself set. A screen with the three admin key slots of each collar (which gateway takes each one), with add and remove.
- **Acceptance:**
  - [x] Test with two simulated gateways that turn search mode on and off in every order: the collar ends up with the right interval.
- **Notes:** the decisions are in ADR-016 (accepted). The administrators are also tested between two nodes that run the real firmware.

### S11-T03 · Backup of each collar's configuration ✅
- **SDD:** §20.8 · **Requirements:** RF-PRV-06 · **Origin:** NF-10 · **Depends on:** S10-T01, S11-T01
- Full snapshot of the collar's configuration after each provisioning or change, stored locally (secrets apart) and included in the backup; guided restoration after a reset, with a diff view.
- **Acceptance:**
  - [x] A simulated collar that was reset recovers its whole configuration.
- **Notes:** the decisions are in ADR-019 (proposed). The copy has what the app manages, and not what other apps change.

---

## S12: Activity per animal

**Goal:** a sports-app style activity log for each animal.

### S12-T01 · Activity metrics engine ✅
- **SDD:** §10.6 · **Requirements:** RF-EST-01, RF-EST-02, RF-EST-03 · **Depends on:** S1-T02, S1-T07, S2-T02
- `:core:domain` (package `activity`): the 11 stages of the §10.6 algorithm as pure functions (stage 2 uses `PositionUncertainty`), `ActivityAccumulator` (incremental) and full computation; `algorithmVersion` as a constant of the algorithm.
- **Acceptance:**
  - [x] Synthetic trajectories with a known theoretical result (straight line, circle, constant climb, zigzag, animal at rest with GPS noise, 5 km jump, long gap): error < 2 % in distance and < 5 % in elevation gain.
  - [x] Property test: incremental and full give the same result for any generated sequence.
  - [x] No literal threshold: they all come from `stats.*`.

### S12-T02 · The user's own track ✅
- **SDD:** §10.6, §20.8 · **Requirements:** RF-EST-04 · **Origin:** REV-05 · **Depends on:** S8-T04, S3-T04
- Recording in `USER_TRACK_POINT` during the outing with `stats.userTrack.intervalSec` (10 s) and `stats.userTrack.minDistanceM` (10 m), inside the foreground service, with the Google-free `LocationSource`.
- **Acceptance:**
  - [x] Instrumented test with mock locations and the screen off (`UserTrackTest`, in `:e2e`).

### S12-T03 · Persistence and live statistics ✅
- **SDD:** §10.6 · **Requirements:** RF-EST-05, RF-EST-10 · **Depends on:** S12-T01, S12-T02
- `ACTIVITY_STATS` table (tested Room migration), which also replaces `OUTING_SUBJECT.farthestM`, recomputation on finish, on edit and when `algorithmVersion` changes (in the process of the app, without `WorkManager`, §10.6); live statistics in the map sheet; trimming and exclusion of animals.
- **Acceptance:**
  - [x] Editing an outing recomputes its metrics. The records come from them, and are not stored (S12-T05).
  - [x] A 10 h outing with 5 animals at 15 s is recomputed in < 1 s (`ActivityTimeTest`: 0.3 s on a computer).
  - [ ] [HUMAN] The same on the reference phone, together with the field test of S14.

### S12-T04 · Outing summary ✅
- **SDD:** §14.6, UJ-08 · **Requirements:** RF-EST-06, RF-EST-07, RF-EST-11 · **Depends on:** S12-T03
- Map with routes and dashed gaps, cards per animal and for the user, comparison, altitude and speed charts with Vico and a cursor synchronised with the map, splits per km (C), a card to share as an image (C).
- **Acceptance:**
  - [x] Screenshots in the light, dark and high-contrast themes; the charts have a screen reader description with the key values.

### S12-T05 · Animal activity and records ✅
- **SDD:** §14.6 · **Requirements:** RF-EST-08, RF-EST-09 · **Depends on:** S12-T03
- Activity tab in the animal sheet: totals per week, month and year (with `stats.weekStartsOn`), chart per period, list of outings, records with a link.
- **Acceptance:**
  - [x] The totals match the sum of the outings in tests with generated data (`PeriodTotalsTest`).

---

## S13: History, diagnostics, settings and usage profiles

**Goal:** a history that can be replayed, support tools and a manageable configuration.

### S13-T01 · History and replay ✅
- **SDD:** §5 (UJ-07), §14.2 · **Requirements:** RF-SAL-04 · **Depends on:** S8-T04
- The animals stay in their last position until the next one, with the age and freshness of then. The user can choose the animals and a part of the outing, and export only that part.
- **Acceptance:**
  - [x] Tests of what is known at each moment, of the pace, and of a part that goes to a file alone.

### S13-T02 · Diagnostics and crash reports ✅
- **SDD:** §17.5, §20.8 · **Requirements:** RF-DIA-01..03, RNF-OBS-01, RNF-SEC-02 · **Depends on:** S4-T02
- Packet and event log (ring buffer), export with masked secrets, local crash report, range test (C). The crash report is optional and shared by hand (email or issue); the project has no server.
- **Acceptance:**
  - [x] An automated test that looks for known keys in an export and does not find them.
  - [x] The report has places only if the user asks for them, and they can read all of it before they save it.
  - [x] The range test draws the RSSI and the SNR against the distance, and on the map.

### S13-T03 · Settings generated from the schema ✅
- **Requirements:** RF-CFG-01..06 · **Depends on:** S1-T03
- The settings UI is generated from `SettingsSchema` (nothing is forgotten), with the default value visible, reset, and an advanced mode with the protocol profile editor.
- **Acceptance:**
  - [x] A test that checks that each key of the schema appears in the UI.

### S13-T04 · Retention ✅
- **SDD:** §10.4 · **Depends on:** S2-T02
- Periodic worker in batches, never during an active outing.

### S13-T05 · Privacy, licenses, intended use and about ✅
- **SDD:** §15.3, §15.4, §20.3 · **Requirements:** RNF-LEGAL-01 · **Origin:** REV-21 · **Depends on:** S3-T07
- Privacy screen with full deletion, third-party licenses generated at build time (F-Droid compatible plugin), trademark notice, disclaimer and terms of use that state the purpose (animals, no tracking of people without consent). No feature that hides the app.

### S13-T06 · Usage profiles ✅
- **SDD:** §20.2, §20.8 · **Requirements:** RF-CFG-07 · **Origin:** REV-17 · **Depends on:** S13-T03
- JSON profiles (hiking with dogs, livestock, rescue, hunting) that set a group of keys; a selector in the onboarding and in settings, with a preview of what changes and an undo option; `ui.usageProfile` becomes "custom" if the user changes a key of the profile.
- **Acceptance:**
  - [x] Applying and undoing a profile leaves the settings exactly as they were.

---

## S14: Polish, quality and release

**Exit:** **v1.0**.

### S14-T01 · Accessibility audit ✅
- **Requirements:** RNF-A11Y-01..04 · Full screenshot matrix; TalkBack review of the journeys UJ-01, UJ-04 and UJ-05.
- **How:** each screenshot also passes the `AccessibilityAudit`, so an unnamed control, a small touch target, a cut text or an announcement without words fails `check`. The journeys were read from what a screen reader would say (`build/screen-reader`). See [accessibility.md](testing/accessibility.md), which also has the steps to repeat them with TalkBack on a phone, for the candidate to v1.0.

### S14-T02 · Base languages ✅
- **Requirements:** RF-CFG-04, RNF-I18N-01/02 · es and en at 100 %, plurals, pseudolocalisation in CI, per-app language (Android 13+).
- **How:** `TranslationsTest` checks that each module has all its texts in each language. Each screenshot test also draws its screen in the two pseudolocales, long words and right to left, and audits them without keeping a picture. The languages are in `locales_config.xml`, which the app, the phone and the build read.

### S14-T03 · Performance ✅
- **Requirements:** RNF-PERF-01..05 · Baseline profiles, macrobenchmarks of startup and of the map, test with 1 million positions.
- **How:** `LargeHistoryTest` and `MarkerLatencyTest` check the queries and the positions that arrive, with limits below those of the design. The module `:benchmark` has the start profile, recorded in an emulator, and the measures of the start, the map and the memory. Only a phone can give those figures, so they wait for the candidate to v1.0: see [performance.md](testing/performance.md).

### S14-T04 · `[HUMAN]` Field test 2 and tuning of defaults
- **Depends on:** the rest of S14 except S14-T09, with S0-T09, S4-T07, S8-T06 and S9-T05 done just before it.
- **Requirements:** RNF-BAT-01 · Results in `docs/testing/field-test-2.md`; update Appendix A of the SDD (or §20.8), `Defaults` and the hardware registry if values change. Includes the consumption with the user's own track on (REV-05).

### S14-T05 · Release ✅
- **SDD:** §17.2–§17.4 · E2E in CI (`main.yml`), `release.yml` with signing from secrets, F-Droid metadata (`fastlane/metadata/android/{es-ES,en-US}`), changelog.
- **How:** a tag starts `release.yml`, which repeats the checks, the tests in an emulator and the two identical builds before it signs. The version is in `app/version.properties`. The steps of the owner (key, environment, first tag, F-Droid request) are in [RELEASES.md](RELEASES.md).

### S14-T06 · Final traceability ✅
- Generate `docs/TRACEABILITY.md`: each M and S requirement of the SDD (those of §20.8 included) → tests that verify it (class and method name). No M requirement without a test.
- **How:** [TRACEABILITY.md](TRACEABILITY.md) has the 146 requirements, and `TraceabilityTest` fails if one is missing or if a test that it names no longer exists. The review found RF-MAP-10 without its measuring tool, which this task adds. What only a phone or a collar can verify is marked so.

### S14-T07 · Open translations ✅
- **SDD:** §20.5 · **Depends on:** S14-T02
- Weblate project connected to the repository; Catalan, Basque, Galician, French, German, Italian and Portuguese open to the community (published when they exceed 90 %).
- **How:** `TranslationsTest` accepts an incomplete language while it is not in `locales_config.xml`, and asks for 90 % to publish it. The project in Weblate has to be created by the owner, with the steps of [TRANSLATIONS.md](TRANSLATIONS.md).

### S14-T08 · SBOM and reproducible builds ✅
- **SDD:** §17.3, §20.5 · **Depends on:** S14-T05
- CycloneDX SBOM attached to each version; reproducible build verified by building twice in CI and comparing; custody of the signing key documented in `docs/RELEASES.md`.
- **How:** `reproducible.yml` builds the app in two folders without the build cache and compares the files byte by byte. `release.yml` attaches the list of components of `cyclonedxDirectBom`.

### S14-T09 · `[HUMAN]` Hardware bench
- **SDD:** §20.5 · **Depends on:** S4-T07
- Claude Code prepares the `hil-nightly.yml` workflow for a self-hosted runner and the test scripts; the owner sets up the runner with two nodes over USB.
- **Prepared:** `hil-nightly.yml` does nothing until the owner sets the variable `HARDWARE_BENCH`. The steps are in [hardware-bench.md](testing/hardware-bench.md). The script that joins the nodes with the tests has not run with hardware yet.
- **Acceptance:**
  - [ ] Nightly workflow green against real hardware.

### S14-T10 · Mutation testing ✅
- **SDD:** §20.5 · Pitest (or a Kotlin equivalent) in `:core:domain` and `:core:geo`, with a documented minimum threshold in CI.
- **How:** Pitest without a plugin, as a task of its own (`mutationTest`), in `main.yml`. The minimums are 88 % in `:core:geo` and 72 % in `:core:domain`, explained in the SDD §16.5. The first run found real gaps, which now have tests: lines that cross half the world, the limits of the protocol profile and the orders about who can change a collar.

### S14-T11 · User documentation and privacy policy ✅
- **SDD:** §20.5, §20.8 · **Origin:** REV-18 · Static website generated from `docs/user/` (getting started, recommended hardware, provisioning, offline maps, how to build your own PMTiles with Planetiler or `pmtiles extract`, troubleshooting) and a public privacy policy.
- **How:** MkDocs builds the website from `docs/user/` in `site.yml`, in strict mode, so a broken link fails. It loads nothing from other sites. It is published from `main` once the owner turns on GitHub Pages.

### S14-T12 · Beta channel ✅
- **SDD:** §20.5 · Pre-releases on GitHub Releases (and the F-Droid beta channel if applicable) with a results form for field testers.
- **How:** a version below 1.0 is marked as a pre-release, and the form is `.github/ISSUE_TEMPLATE/field-test.yml`. On F-Droid, a version newer than the current one of its metadata is a beta, only for whoever asks for them.
