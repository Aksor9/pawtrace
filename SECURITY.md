# Security policy

## Report a vulnerability

Do not open a public issue. Use [private vulnerability reporting](https://github.com/Aksor9/pawtrace/security/advisories/new) and include the affected version, the steps to reproduce and the impact.

This is a volunteer project. We aim to acknowledge a report within 7 days, agree on a disclosure date with you, and credit you unless you prefer otherwise.

## Supported versions

Only the latest release gets security fixes. There are no releases yet.

## In scope

- Exposure of channel keys, Bluetooth PINs, API keys or stored positions.
- Processing of hostile input: radio packets, group packages, QR codes, map files and catalogues.
- Any network request other than downloading maps and the map catalogue.

Report flaws in the radio firmware or protocol to the [Meshtastic project](https://github.com/meshtastic/firmware/security).
