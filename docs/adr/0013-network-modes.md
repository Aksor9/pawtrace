# ADR-013: How the two network modes set the radio

- **Status:** Proposed. Both presets are settings, so it can be changed without a new version.
- **Date:** 2026-12-25

## Context

The user chooses who repeats the positions of the collars (RF-PRV-09, REV-13): the public mesh around, or only their own nodes. The main channel is private in both cases (SDD §9.8). REV-13 assumes that another channel name is enough for an isolated network, because the name decides the [frequency slot](https://meshtastic.org/docs/configuration/radio/lora/).

That is not true in Europe. The band of `EU_868` goes from 869.40 to 869.65 MHz, and with the usual presets [it has only one slot](https://meshtastic.org/docs/overview/radio-settings/). A network with another name would be on the same frequency and with the same preset as everybody else: it would lose nothing of the traffic around, and its own packets would still use the time of the others.

| | Speed | Link budget |
| --- | --- | --- |
| `LONG_FAST`, the usual one of the public mesh | 1.07 kbps | 153 dB |
| `MEDIUM_SLOW` | 1.95 kbps | 150.5 dB |
| `MEDIUM_FAST` | 3.52 kbps | 148 dB |

Two nodes with a different preset do not hear each other, even on the same frequency.

## Decision

| Mode | Preset | Frequency slot |
| --- | --- | --- |
| Shared public mesh | `prv.sharedPreset`, by default `LONG_FAST` | That of the public mesh, set by hand, because another channel name would move it |
| Isolated network | `prv.isolatedPreset`, by default `MEDIUM_SLOW` | The one of the channel name, where there is more than one |

- The preset is what isolates the network in every region, and the slot helps where it can.
- `MEDIUM_SLOW` loses 2.5 dB, and in exchange each packet uses about half of the time. The slower presets reach further, but they keep the air busy for longer, which is what this mode wants to avoid.
- The mode belongs to the group, as the channel. The app says that all the nodes have to be written again after a change, and before a collar is set up it checks that the node of the user has the same.

## Consequences

- In the isolated mode, nobody else repeats a packet, and the range of each hop is a little shorter.
- Some areas have a public mesh with another preset. The user can set `prv.sharedPreset` to that one.
- The real range of both presets is still to be measured with the collars in the mountain (S9-T05).
