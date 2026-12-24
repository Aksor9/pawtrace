# ADR-011: Two more permissions, to restart and for Wi-Fi nodes

- **Status:** Proposed. It is in the code so that it can be tried, and the owner of the project has not confirmed it yet. It has a commit of its own, `feat(app): go on after a phone restart, and reach Wi-Fi nodes on Android 17`. To take it out, revert that commit and remove what the gateways screen does with `ALLOW_LOCAL_NETWORK`.
- **Date:** 2026-12-24

## Context

Two things that the app has to do need permissions that are not in the list of SDD §15.1:

- **An outing that goes on after restarting the phone** (REV-19). Only the apps with `RECEIVE_BOOT_COMPLETED` know that the phone has started. Without it, the outing stops until the user opens the app, and nothing warns them.
- **A node over Wi-Fi on Android 17** (RF-CON-03). An app that targets API 37 needs [`ACCESS_LOCAL_NETWORK`](https://developer.android.com/privacy-and-security/local-network-permission) to connect to any address of the local network. Without it, the connection only times out, as if the node were off.

## Options

1. Declare both.
2. Declare neither: the outing stops after a restart, in silence, and Wi-Fi nodes do not work on Android 17.
3. Only one of them.

## Decision

Declare both.

- `RECEIVE_BOOT_COMPLETED` is a normal permission: Android grants it when installing and shows no dialog. The app uses it only to go on with an outing that was active. If there is none, it does nothing.
- `ACCESS_LOCAL_NETWORK` is asked for only when the user connects to a node over Wi-Fi. It belongs to the group of nearby devices, so whoever has already allowed Bluetooth sees no new dialog.

## Consequences

- The list of permissions in the store and in the settings of the phone has two more lines.
- When the user does not allow the local network, the app says so (`CON-010`) instead of trying again and again.
- What happens after a restart in each version is in [Android in the background](../testing/android-background.md).
