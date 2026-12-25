# ADR-007: No Google Play Services

- **Status:** Accepted

## Context

The app must run on phones without Google services and be publishable on F-Droid.

## Options

- Android system APIs and free libraries only.
- Google's fused location provider and ML Kit.

## Decision

No Google Play Services artifact, direct or transitive.

- Location uses `LocationManager`. `LocationManager.FUSED_PROVIDER`, available from Android 12, **is allowed**: it is part of Android and not of Google Play Services. Earlier versions use `GPS_PROVIDER`.
- QR codes use ZXing and CameraX.

## Consequences

The build fails if a `com.google.android.gms` or `com.google.firebase` artifact reaches a classpath, and an architecture test rejects imports. The network location provider does not work offline, so GPS is the main source.

The app always asks for high accuracy, also with the fused provider: its balanced accuracy may never turn on the GPS and rely on mobile masts and Wi-Fi, which the mountains do not have. The battery is saved with the pace instead (`LocationPace`): the interval depends on what the location is for (RNF-BAT-02, REV-05). Android also accepts a minimum distance, but the GPS works the same with it, and the app could not tell a user who rests from one whose GPS says nothing. So `stats.userTrack.minDistanceM` only decides what the track of the user stores.

The arrow of the screen to navigate needs the height of the user above the sea, because that is what the collars say. Android knows it since version 14. In earlier versions `Location.altitude` is above the ellipsoid, about 50 metres more in the Pyrenees, so the app corrects it with what the GPS of the phone says about the sea level in its GGA sentences (`addNmeaListener`). A phone that does not say it has no height difference. We ruled out `androidx.core:core-location-altitude`, which carries its own model but also Room and Protobuf.
