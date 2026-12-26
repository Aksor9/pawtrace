# Performance

How the app is measured against RNF-PERF-01 to 05, and what is left for a phone.

## What the computer checks

| Requirement | Automatic check |
|---|---|
| Queries of the map with 1 million positions, under 50 ms (04) | `LargeHistoryTest` fills a database with 1 million positions and fails if a query of the map takes 50 ms, or a quarter of what it takes to go through the whole table in the same computer. The second limit is the strict one, about 15 ms in a fast computer, and it is there because a phone is slower |
| A position on the map in less than 1 s, for 95 of 100 (02) | `MarkerLatencyTest` receives positions with 100 animals and measures until the map has them. It fails above 250 ms, for the same reason. The drawing itself is not included |

The other figures depend on the processor, on the graphics chip and on the storage of the phone. Those of an emulator mean nothing, so no automatic check pretends to verify them.

## What a phone measures

The module `:benchmark` drives the app from outside, in the demo mode, so that every phone does the same:

| Test | Requirement |
|---|---|
| `startWithTheProfile` | Cold start, in `timeToInitialDisplay`, and the map, in `timeToFullDisplay` (01) |
| `startWithoutTheProfile` | The same without the profile, to know what it is worth |
| `moveTheMap` | Frames while the map moves (03) and the most memory in use (05) |

They need a phone with Android 10 or later, connected by USB, with the battery above 25 % and nothing else open. The tests erase the data of PawTrace in that phone, so make a backup first.

```bash
./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest
```

The results are in `benchmark/build/outputs/connected_android_test_additional_output/`. Write the model of the phone, the version of Android and the figures in the table below. This belongs to the tests of the candidate to v1.0.

| Date | Phone | Android | Start | Map | Slow frames | Memory |
|---|---|---|---|---|---|---|
| Pending | | | | | | |

## The start profile

Android compiles an app little by little, while it is used. The file `app/src/main/generated/baselineProfiles/baseline-prof.txt` lists what the app needs to start and to show the map, so that the phone compiles it during the installation. The file is in the repository because generating it needs a device, and because the build has to give the same result everywhere.

Generate it again after a large change in the first screens, in Compose or in MapLibre, with a phone or an emulator with root access (Android 9 or later) connected:

```bash
./gradlew :app:generateBaselineProfile
```

An old profile does no harm: Android ignores the lines whose code no longer exists.
