# Hardware registry

What each model of tracker can do lives in one JSON file per model, in `core/domain/src/main/resources/hardware/`. The name of the file is the name of the model in Meshtastic ([`HardwareModel`](https://github.com/meshtastic/protobufs/blob/master/meshtastic/mesh.proto)), for example `TRACKER_T1000_E.json`. Supporting another model takes a new file and no code (RF-PRV-07). A model without a file gets conservative capabilities: the app promises nothing about it.

| Field | Meaning |
| --- | --- |
| `schemaVersion` | Version of this format: 1 |
| `hwModel` | The same name as the file |
| `verified` | The values were checked with a real device. Documentation alone is not enough |
| `hasBuzzer` | It can ring |
| `listensBetweenBroadcasts` | With the tracker role, its radio listens between broadcasts, so that commands arrive |
| `positionFlags` | Optional fields that it can add to its positions |
| `bluetoothModes` | `RANDOM_PIN` (needs a screen), `FIXED_PIN`, `NO_PIN` |
| `battery` | Optional. Capacity in mAh and charge (%) at several voltages, from 100 to 0 |
| `minPositionReplySec` | Optional. It ignores position requests that arrive closer than this |

Every file is validated by the tests, and an invalid one is rejected with the name of the wrong field.

## Where the values come from

**`TRACKER_T1000_E`**, not verified yet: the hardware spike (S0-T09) has to confirm it, `listensBetweenBroadcasts` above all, which stays `false` until then.

- Buzzer and 700 mAh battery: [Seeed Studio wiki](https://wiki.seeedstudio.com/t1000_e_intro/).
- Battery curve: `OCV_ARRAY` in the [variant of the firmware](https://github.com/meshtastic/firmware/blob/master/variants/nrf52840/tracker-t1000-e/variant.h).
- Three minutes between position replies: [`PositionModule.cpp`](https://github.com/meshtastic/firmware/blob/master/src/modules/PositionModule.cpp).
- Bluetooth modes: it has no screen to show a random PIN.
