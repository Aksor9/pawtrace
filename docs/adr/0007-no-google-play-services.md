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

The app always asks for high accuracy, also with the fused provider: its balanced accuracy may never turn on the GPS and rely on mobile masts and Wi-Fi, which the mountains do not have. The battery is saved with the pace instead (`LocationPace`): the interval and the minimum distance depend on what the location is for (RNF-BAT-02, REV-05).
