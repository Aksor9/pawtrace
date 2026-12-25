# ADR-017: The usage profiles and their values

- **Status:** Proposed. The values are a starting point, without field tests. They live in one JSON file, so they can change without touching the code.
- **Date:** 2026-12-25

## Context

The SDD asks for profiles that adjust many settings at once (RF-CFG-07, REV-17), and says which ones there are: hiking with dogs, livestock, rescue and hunting. It does not say which settings each one changes, nor their values. It asks for a preview, an undo that leaves the settings exactly as they were, and a mark of "custom" when the user changes something by hand.

## Decision

**What they change.** Only what depends on the animal and on how far it goes. The rest, such as the units or the colours, is a matter of taste and stays as it is.

| Setting | Usual value, and hiking with dogs | Livestock | Rescue | Hunting |
| --- | --- | --- | --- | --- |
| `alert.leash.distanceM` | 300 | 2,000 | 1,000 | 1,500 |
| `alert.immobile.durationMin` | 20 | 360 | 10 | 10 |
| `alert.speed.thresholdKmh` | 15 | 10 | 15 | 40 |
| `alert.lowBatteryPct` | 20 | 30 | 20 | 20 |
| `alert.unknownPaceSilenceSec` | 1,200 | 7,200 | 1,200 | 1,200 |
| `fresh.expectedIntervalSec` | 60 | 900 | 60 | 60 |
| `tpl.tracker.positionBroadcastSecs` | 60 | 900 | 60 | 60 |
| `tpl.tracker.gpsUpdateIntervalSecs` | 30 | 900 | 30 | 30 |
| `tpl.tracker.deviceTelemetrySecs` | 900 | 3,600 | 900 | 900 |
| `cmd.outingMode.enabled` | No | No | Yes | Yes |
| `cmd.outingMode.intervalSec` | 30 | 30 | 20 | 30 |
| `cmd.outingMode.gpsUpdateIntervalSec` | 15 | 15 | 10 | 15 |
| `conn.keepServiceOutsideOutings` | No | Yes | No | No |
| `pos.trackDurationMin` | 30 | 720 | 240 | 120 |
| `retention.positionsOutsideOutingsDays` | 30 | 90 | 30 | 30 |

Why:

- **Livestock** lives outdoors for months. A position every 15 minutes is enough to find a cow, and saves battery. A cow lies down for hours, so it is not strange that it does not move. When something runs after the herd, it goes at more than 10 km/h for a while.
- **Rescue and hunting** dogs work far from the user. A dog that stays still may have found something or be hurt, so the user wants to know it soon. The collars are only faster during the outing, with the outing mode, and not from their template: several collars that speak every 30 seconds all day would fill the channel (§9.7).
- **Hiking with dogs** is what the app does without a profile. Its entry in the file is empty, so that the usual values are only in `Defaults`.

**All of them decide the same settings.** Each profile lists only what it does differently, and the rest of the group goes back to the usual value. So nothing of a profile stays when the user chooses another one.

**Undo.** The app stores what the settings of the group were, in `ui.usageProfileBefore`, and undoing puts them back, also those that had never been changed. Only the last profile can be undone, and only while the user has not changed anything that it decides, because afterwards "as it was" has no clear meaning.

**Custom.** When a setting of the group changes in any screen, the profile becomes "custom". The rule is in `AppSettings`, so no screen can forget it. A change to the same value does not count.

**Where.** In the settings, and the first time that the app opens with real collars, before connecting the node, because the template of the first collar depends on it. The user can leave it for later.

## Consequences

- The alerts of the app only work during outings, and a profile does not change them, because they are not settings but rules that the user can edit. For livestock, the preview says how to have them all day.
- The collars that already work keep their intervals until the user sets them up again. The preview says so.
- The outing mode costs battery and airtime, and usually the app says how much before turning it on. Here the preview says that it costs battery and that it needs a private channel.
- An animal with its own value of a setting keeps it.
- Another profile needs an entry in the file, a value in `UsageProfile` and its texts.
