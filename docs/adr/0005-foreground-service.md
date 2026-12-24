# ADR-005: Run the foreground service only during outings

- **Status:** Accepted

## Context

Receiving positions with the screen off needs a foreground service, which uses battery.

## Options

- Run the service during outings, or when the user asks to keep the connection.
- Run it all the time.

## Decision

The service lives during outings, or when the user enables it.

## Consequences

- It uses less battery. Outside an outing, the connection depends on the app being in the foreground.
- Android can kill the process or refuse to start the service from the background. The app recovers by itself when Android allows it, and otherwise it stops and says so with a notification. What each version allows is in [Android in the background](../testing/android-background.md).
- The service starts with `startService` when the app is on screen, because `startForegroundService` closes the app if a slow phone takes some seconds to draw the first map.
