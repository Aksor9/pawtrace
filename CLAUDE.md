# CLAUDE.md — PawTrace

PawTrace is a free (GPL-3.0), offline-first Android app that locates animals in the mountains with LoRa trackers and the Meshtastic mesh, with no coverage and no internet. This file tells you how to work in the repository. The full specification is in the documents below: read them before you write code.

## Source documents, in order of authority

1. `docs/SDD.md`: the design specification. Requirements (RF-*, RNF-*), architecture, protocol, data model, state machines, and Appendix A (parameters and defaults). **It is the source of truth.** Inside the SDD, the approved decisions of section 20.8 take precedence over whatever they change in sections 1 to 19 (new requirements, new or replaced parameters, milestones).
2. `docs/adr/`: architecture decisions. An accepted decision takes precedence over an ambiguous sentence in the SDD.
3. `docs/SPRINTS.md`: the work plan. Always work on the first unfinished task whose dependencies are ✅, unless the user points to another one.
4. This file: how to work.

If a decision changes the scope or the requirements, update all three documents at once.

## Workflow for each task

1. Read the task in `docs/SPRINTS.md` and ALL the SDD sections that it cites.
2. Before touching code, summarise in 3 to 6 lines what you will do and in which modules. Split a large task into steps and show them.
3. Write the domain tests first, or together with the code.
4. Implement, respecting the architecture rules below.
5. Run `./gradlew check`. A task is not finished with failures, disabled tests or lowered thresholds.
6. Tick the criteria in `docs/SPRINTS.md` and mark the task title with ✅.
7. One commit per task, with Conventional Commits in English: `feat(map): render subject freshness styles [S3-T03]`.
8. `[HUMAN]` tasks need hardware or a decision from the owner. Prepare everything you can (checklists, scripts, templates), then stop and ask for the result. The ones that need hardware wait for the candidate to v1.0 and block nothing until then (see the start of `docs/SPRINTS.md`).

## Commands

```bash
./gradlew assembleDebug            # build
./gradlew check                    # format, detekt, Lint, tests and coverage (before every commit)
./gradlew spotlessApply            # format the code
./gradlew :core:domain:test        # tests of a JVM module
./gradlew :core:database:testDebugUnitTest   # tests of an Android module (Robolectric)
./gradlew :core:map-ui:connectedDebugAndroidTest # instrumented tests, with an emulator running
./gradlew :e2e:connectedDebugAndroidTest         # tests that kill the app, with an emulator running
./gradlew :core:geo:mutationTest   # changes the code in small ways to see if the tests notice (also :core:domain)
./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest # start, map and memory, only on a real phone
./gradlew koverHtmlReport          # coverage report
./gradlew recordRoborazziDebug     # new reference screenshots, after an intended change (look at them)
./gradlew --write-verification-metadata sha256 check assembleDebug koverXmlReport # after changing a dependency
```

`check` compares the screenshots with `verifyRoborazziDebug`. The instrumented tests need an emulator or a phone, and only the modules with the plugin `pawtrace.instrumented` have them. If a command does not exist yet because its task is not done, say so. Do not invent it.

Generate that file with an empty Gradle home (`GRADLE_USER_HOME=$(mktemp -d)`) and `--no-build-cache`. With a warm cache, Gradle leaves out files that it does not need to download again, and CI then fails.

After changing the version of the Android Gradle Plugin, also add the `osx` and `windows` checksums of `aapt2` to `gradle/verification-metadata.xml`, because Gradle writes only those of the current system.

## Architecture (SDD §8)

- Hexagonal, in Gradle modules. `:core:common`, `:core:model`, `:core:geo` and `:core:domain` are **pure Kotlin JVM**: never import `android.*`, MapLibre, Room or Meshtastic types there.
- The adapters (`:core:mesh`, `:core:database`, `:core:datastore`, `:core:maps`, `:core:location`, `:core:notifications`) implement ports defined in `:core:domain`.
- A `:feature:*` never depends on another `:feature:*`. `:app` resolves navigation between features with typed routes.
- Only `:app` knows the adapters, and it injects them with Hilt.
- The generated types of the Meshtastic protocol **never leave `:core:mesh`**: map them to `MeshEvent` and domain types.
- Room is the source of truth (ADR-004). The UI reads reactive queries, never mesh events.
- Unidirectional UI: each screen exposes an immutable `UiState`, receives `UiEvent` and emits one-shot `UiEffect`.

## Non-negotiable rules

These rules implement principles P1 to P9 of the SDD (§2.5). Breaking one is a defect even if the tests pass.

1. **Nothing hard-coded.** Every parameter of Appendix A comes from `SettingsRepository`, and its default lives only in `Defaults`. Protocol constants (UUIDs, MTU, frame bytes, ports, timings) live only in `DefaultProtocolProfile` (JSON resource) and are read from `ProtocolProfile`. No number of animals, name, colour or UUID in business code.
2. **Store before showing.** Every received position is written to Room in a transaction before the UI sees it (RNF-REL-01).
3. **Age always visible.** No position is shown without its age and its freshness state (§11.2).
4. **Injected time.** Use the `Clock` port. `System.currentTimeMillis()`, `Instant.now()` and `Clock.System.now()` are forbidden outside the adapter (a detekt rule checks it).
5. **Errors as values.** Use cases return `AppResult<T>`, and exceptions do not cross layers. Each `AppError` has a stable code, a localizable message and a suggested action.
6. **Text in resources.** All visible text is in `strings.xml`, in Spanish and English, with `plurals` for plurals. Identifiers, KDoc, comments, commits and documentation are in English.
7. **No Google Play Services** (ADR-007): location with `LocationManager`, QR with ZXing and CameraX.
8. **Network only for maps and the catalogue.** No other request, no analytics, no SDK that sends data.
9. **Protected secrets.** Channel keys, API keys and passwords live only in `SecretStore` (Keystore). Never in logs, Room, DataStore, `toString()` or error messages.
10. **Accessibility.** Touch targets ≥ 48 dp (≥ 56 dp for critical actions), a `contentDescription` on everything interactive, and no state shown by colour alone.

## Meshtastic (SDD §9)

- ADR-001: we use the engine of the official SDK with our own transports. It owns the handshake, frame codec, request correlation and session passkeys.
- The SDK uses the fixed nonces that the firmware reserves for a staged handshake (69420 and 69421). `Ready` arrives only when the handshake completes.
- Use the SDK's in-memory storage and never log `RadioClient.fromRadio` unredacted, because it carries channel keys.
- BLE: one GATT operation at a time, in a serialized queue with a timeout. Request the MTU of the profile. After each `FromNum` notification, read `FromRadio` in a loop until it is empty. On status 133, close the GATT and retry after a delay.
- Coordinates are integers in 1e-7 degrees (`latitude_i`, `longitude_i`). Discard (0, 0) and out-of-range values.
- Every outgoing command goes through `CommandScheduler` (airtime budget, priorities, `queueStatus`).
- Never change radio parameters (region, preset) outside the provisioning wizard, and only after the user confirms the diff view.
- Changes of the collar interval (normal, outing and search profiles) follow the state machine of §9.8: read the real value before changing it, change the reporting and GPS intervals together, confirm with evidence, and always restore. A collar must never stay in a fast profile without the UI showing it.
- The interval profiles need a private main channel. In the public one, the recent firmware raises the interval to one hour when the node restarts (§9.8).
- To test against the real firmware without a radio, see `docs/COMPATIBILITY.md`.
- To develop and test without hardware, use `:core:mesh-simulator` and its scenarios in `src/main/resources/scenarios/`.

## Decisions of the v1.1 review (SDD §20.8)

- **Accuracy:** `precision_bits` is a privacy truncation, not the GPS error. Uncertainty is DOP × `pos.uereM`, plus the truncation if there is any. Without data it is "unknown accuracy".
- **Position flags:** without `tpl.tracker.positionFlags` the collar sends no altitude, DOP, satellites or speed. No feature may assume that they arrive: always treat them as optional.
- **Freshness and alerts:** thresholds are computed from the effective expected interval (the confirmed profile of the collar, or the observed median), never from fixed seconds. "Lost" needs a critical alert or a manual mark.
- **Node database positions:** those that arrive in `node_info` during the handshake (`source = NODEDB`) are old. They use the time of the fix, do not trigger or resolve alerts, and do not count as recent reception.
- **Location without Google:** `LocationManager.FUSED_PROVIDER` (part of Android 12+) or `GPS_PROVIDER`, never `com.google.android.gms`.
- **Bluetooth security:** no provisioned node keeps the default PIN. The random PIN lives in `SecretStore`.
- **Out of scope:** do not implement the community lost mode, our own map mirror, the lost animal kit, or anything marked as not approved in §20.8, even if §20.4 describes it.

## Activity (SDD §10.6)

- Metrics are derived data: never modify positions to compute them. Store `algorithmVersion` and recompute when it changes.
- The incremental (live) and full computations share the same code and must give the same result.
- Show every metric with its data quality (median interval, coverage). The measured distance is a minimum: never present it as exact.

## Maps (SDD §12)

- Every region ends as a local PMTiles file, loaded with `pmtiles://file://<absolute path>` (MapLibre Android ≥ 11.7). `pmtiles://asset://` does not work.
- Rendering never makes network requests. Glyphs are bundled in `assets/` or come from the fonts of the phone, and the app draws the map icons at runtime (ADR-002). A character without a font leaves a hole in the map, so do not remove `blank.ttf`.
- Declare `raster-dem` sources in the style JSON, because the programmatic API cannot set the encoding.
- Respect the `policy` of each source in the catalogue. Never add the openstreetmap.org tiles to the catalogue for offline download.

## Android

- `minSdk 26`, with `compileSdk` and `targetSdk` on the latest stable API. JDK 21.
- Foreground service `MeshForegroundService` with types `connectedDevice|location`, alive during outings (ADR-005).
- Ask for permissions in context and with an explanation (SDD §15.1). Do not request `ACCESS_BACKGROUND_LOCATION` or the battery optimisation exemption.
- `RECEIVE_BOOT_COMPLETED` and `ACCESS_LOCAL_NETWORK` are provisional until the owner confirms ADR-011. Keep what depends on them easy to remove.
- Export and import files only with the system picker (SAF), without storage permissions.

## Tests (SDD §16)

- Domain, geodesy, state machines, alert engine, decoder and PMTiles: JUnit Jupiter with `FakeClock` and the fakes of `:core:testing`. Target coverage ≥ 80 %.
- Repositories and Room: Robolectric with an in-memory database, reusing the contract tests of the ports.
- Network: MockWebServer, range requests included.
- UI: Compose UI Test for flows, and Roborazzi for screenshots of the 4 states (loading, empty, error, content) in light, dark and high-contrast themes, and with the font at 200 %.
- Protocol: fixtures in `core/mesh/src/test/resources/fixtures/`. Never change a fixture to make a test pass: if the fixture is right, the code is wrong.
- Do not use `@Ignore` to move on. Fix an unstable test, or open a task and say so.

## Identifiers

- Base package: `org.pawtrace` (provisional, open question in SDD §18.3). Each module uses `org.pawtrace.<area>.<module>`, for example `org.pawtrace.core.domain` or `org.pawtrace.feature.map`.
- `applicationId`: `org.pawtrace.app` (provisional). Both are defined in one place, `AndroidConventions.kt` in `build-logic`.

## When in doubt

- If the SDD does not cover a case, choose the most conservative option under principles P1 to P9, implement it behind an interface that is easy to change, and record it in a new ADR with status "Proposed". Mention it when you finish the task.
- If a decision is irreversible or changes the scope (license, heavy new dependencies, published data schema, new permissions), ask first.
- If a dependency or API does not behave as the SDD says, check its official documentation, record the difference in the matching ADR and propose the correction to the SDD.

## What not to do

- Do not rewrite modules outside the task in passing. If you see an unrelated problem, mention it in your answer.
- Do not add a dependency without justifying it in the commit description, and none with a license incompatible with GPL-3.0 or that needs Google Play Services.
- Do not use `GlobalScope`, `runBlocking` in production code, or `!!` without a comment that justifies it.
- Do not use `lateinit` for UI state, or `LiveData` (use `StateFlow`).
- Do not include "Meshtastic" in the app name or use its logo.
