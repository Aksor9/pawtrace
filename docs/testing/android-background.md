# Android in the background (S4-T04)

What each version of Android lets the app do when an outing is in progress and nobody is looking at the screen (REV-19). The app must go on, or tell the user that it can not. It must never stop in silence.

## Results

Emulators with the AOSP images `aosp_atd;x86_64`, on 2026-12-24, with the debug build and a recorded gateway over TCP.

| In the middle of an outing | Android 12 (API 31) | Android 14 (API 34) | Android 17 (API 37) |
| --- | --- | --- | --- |
| Android kills the process | Goes on by itself. Service after 3 s, connected after 5 to 8 s | Goes on by itself. Connected after 9 to 14 s | Goes on by itself. Service after 7 s |
| The app is updated | Goes on by itself. Once, with the computer overloaded, Android did not allow it: "Tap to resume tracking" | Goes on by itself | Goes on by itself |
| The user removes the app from the recent ones | Nothing changes | Nothing changes | Nothing changes |
| The phone restarts | Goes on by itself. Once, on the first start after installing, Android did not allow it: "Tap to resume tracking" | Goes on by itself | Goes on by itself |
| The Bluetooth permission is taken away | Goes on over Wi-Fi | "Tap to resume tracking" | "Tap to resume tracking" |

- The times include the wait before reconnecting. The emulators had no hardware acceleration, so a real phone should be faster.
- Since Android 14, a service that starts in the background can not use the location. After any of these events, the own position comes back when the user opens the app. The connection with the collars does not depend on it.
- Since Android 14, the service needs the Bluetooth permission or the location with the app on screen. A user who only uses Wi-Fi and has allowed neither has no service in the background, and sees "Tap to resume tracking" when leaving the app.
- To go on after a restart of the phone, the app needs `RECEIVE_BOOT_COMPLETED` ([ADR-011](../adr/0011-restart-and-local-network-permissions.md)). Without it, the outing stops in silence until the user opens the app.
- Android 17 does not let the app reach a node over Wi-Fi without `ACCESS_LOCAL_NETWORK`: the connection only times out.

## Repeat it

The first row and the last one are automatic, in `:e2e`, and so is that the app stores where the user goes with the screen off. They need a running emulator, and they delete the data of the debug build:

```bash
./gradlew :e2e:connectedDebugAndroidTest
```

The rest is by hand. The debug build starts an outing from the computer, with a node over Wi-Fi:

```bash
adb shell am broadcast -n org.pawtrace.app/.debug.OutingReceiver --es host 192.168.1.20 --ei port 4403
adb shell am broadcast -n org.pawtrace.app/.debug.OutingReceiver --ez finish true
```

- **Kill the process:** `adb shell run-as org.pawtrace.app kill -9 $(adb shell pidof org.pawtrace.app)`.
- **Update the app:** install the same APK again with `adb install -r`.
- **Restart the phone:** `adb reboot`, and unlock it.
- **See the service:** `adb shell dumpsys activity services org.pawtrace.app`. It has to say `isForeground=true`.

## Not tested yet

The battery savers of each manufacturer, which close apps in their own way. They need real phones (S4-T07, S14).
