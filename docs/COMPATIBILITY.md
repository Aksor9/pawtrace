# Compatibility

What PawTrace is tested with. Everything here was seen by a test, not deduced from the documentation of Meshtastic.

## Firmware

Meshtastic publishes its firmware also as a program for Linux, [`meshtasticd`](https://meshtastic.org/docs/software/linux/), which can simulate its radio. The tests of [`RealFirmwareTest`](../core/mesh/src/test/kotlin/org/pawtrace/core/mesh/firmware/RealFirmwareTest.kt) connect the adapter of the app to it over TCP.

| Version | Tested on | Region | Configuration | New node | Gateway status | No answer |
| --- | --- | --- | --- | --- | --- | --- |
| 2.8.4 (alpha) | 2026-12-25 | ✅ | ✅ | ✅ | ✅ | ✅ |
| 2.8.3 | 2026-12-24 | ✅ | ✅ | ✅ | ✅ | ✅ |
| 2.7.26 (beta) | 2026-12-24 | ✅ | ✅ | ✅ | ✅ | ✅ |
| 2.7.15 | 2026-12-24 | ✅ | ✅ | ✅ | ✅ | ✅ |
| 2.6.11 | 2026-12-24 | ✅ | ✅ | ✅ | ✅ | ✅ |
| 2.5.20 | 2026-12-24 | ✅ | ✅ | ✅ | ✅ | ✅ |

- **Region:** a node without one is detected, and works after setting it.
- **Configuration:** it can be read and changed, and the changes are still there after the node restarts.
- **New node** (tried on 2026-12-25): without a region, it gets in one write its region, the radio of the network, the private channel, a name and an administrator. It makes its keys and keeps everything after it restarts. In 2.7.26 it also gets its own Bluetooth PIN.
- **Gateway status:** the battery and the use of the channel arrive.
- **No answer:** the app says that nobody answered to a message. Firmware 2.8 tries for longer and the app stops waiting first, so both ways count as the same.

The app does not work with a gateway older than 2.5.0. With one that is newer than the last version of this table, it works and shows a warning. Both limits are in the [protocol profile](../core/domain/src/main/resources/protocol/default-profile.json) (`minFirmware` and `lastTestedFirmware`).

These tests have no radio, no Bluetooth and no GPS. What needs them is in the [hardware checklist](testing/hardware-checklist.md).

## Public channel

A recent node in the public channel does not keep a short position interval. In the versions that we have tried, this starts between 2.7.15 and 2.7.26.

| Main channel | Interval that is set | After a restart, 2.5.20 to 2.7.15 | After a restart, 2.7.26 to 2.8.4 |
| --- | --- | --- | --- |
| Public: the key is the one that everyone knows | 60 s | 60 s | 3600 s |
| Private: a key of 32 bytes | 60 s | 60 s | 60 s |

The node says that it has accepted the change, and it does not warn. So the collars need a private channel ([SDD §9.8](SDD.md#98-interval-profiles-of-the-collar)). It is measured with fixed intervals (`position_broadcast_smart_enabled` off) and whole positions (`position_precision` 32).

## Orders to a collar

[`RemoteFirmwareTest`](../core/mesh/src/test/kotlin/org/pawtrace/core/mesh/firmware/RemoteFirmwareTest.kt) uses two nodes. The app connects to one of them, and gives orders to the other through it, as it does with a collar ([SDD §9.8](SDD.md#98-interval-profiles-of-the-collar)). Without a radio, the nodes hear each other through the local network. The packets and their encryption are the same.

| Version | Tested on | It changes its intervals, and goes back | It does not obey a stranger | It obeys as soon as it is set up | It takes three administrators, and gives them back | Its Bluetooth goes off and comes back |
| --- | --- | --- | --- | --- | --- | --- |
| 2.8.4 (alpha) | 2026-12-25 | ✅ | ✅ | ✅ | ✅ | ✅ |
| 2.8.3 | 2026-12-25 | ✅ | ✅ | ✅ | ✅ | Not tried |
| 2.7.26 (beta) | 2026-12-25 | ✅ | ✅ | ✅ | ✅ | ✅ |
| 2.7.15 | 2026-12-25 | ✅ | ✅ | Not tried | Not tried | Not tried |

- **It changes its intervals:** they are read, changed, read again after the collar restarts, and restored.
- **It does not obey a stranger:** a collar refuses a gateway whose key is not among its administrators, and the app says so.
- **It obeys as soon as it is set up:** the app sets up a new collar, comes back to the gateway, and the collar answers its first order without waiting for the ten minutes.
- **It takes three administrators:** the gateway adds two more keys, reads the three after the collar restarts, and removes them. The collar still understands the gateway, so it has kept its own key.
- **Its Bluetooth goes off and comes back:** with another PIN, and it is the same after the collar restarts. These nodes only keep the setting, because they have no Bluetooth.
- **Older versions:** they can not be tried like this. In 2.6.11 the simulated radio turns off the encryption between nodes, and 2.5.20 can not send its packets to the local network.

Each node needs the key of the other. They introduce themselves through the mesh, but at most every ten minutes, so the test introduces them with `add_contact`.

## Models

| Model | Role | State |
| --- | --- | --- |
| SenseCAP T1000-E | Collar | Planned. Not tested yet |
| LilyGO T-Beam Supreme | Gateway | Planned. Not tested yet |

The first test with real devices is S4-T07. How to support another collar is in the [hardware registry](hardware-registry.md).

## Repeat it

With Docker, and a node that nobody else uses:

```bash
docker run --detach --name node --restart always --publish 127.0.0.1:4403:4403 meshtastic/meshtasticd:beta-alpine meshtasticd --sim
./gradlew :core:mesh:testDebugUnitTest --tests "org.pawtrace.core.mesh.firmware.*" -Ppawtrace.firmwareNode=127.0.0.1:4403
docker rm --force node
```

For the orders to a collar, two nodes. Here the simulated radio comes from a file, because with `--sim` the firmware turns off the encryption between nodes:

```bash
printf 'Lora:\n  Module: sim\n' > sim.yaml
for node in "gateway 4403 100" "collar 4404 101"; do
  set -- $node
  docker run --detach --name "$1" --restart always --publish "127.0.0.1:$2:4403" --volume "$PWD/sim.yaml:/etc/meshtasticd/config.yaml:ro" meshtastic/meshtasticd:beta-alpine meshtasticd --hwid "$3"
done
./gradlew :core:mesh:testDebugUnitTest --tests "*.RemoteFirmwareTest" -Ppawtrace.firmwareNode=127.0.0.1:4403 -Ppawtrace.firmwareCollar=127.0.0.1:4404
docker rm --force gateway collar
```

`--restart always` is necessary: when this node restarts, its program ends. Version 2.5 does not know `--sim`, and simulates its radio without it. Without the properties, Gradle leaves these tests out.

A [workflow](../.github/workflows/nightly-firmware.yml) runs them every night against the oldest version and the newest ones, `beta` and `alpha`. When the newest one passes, update the table, `lastTestedFirmware`, and the row of SDD §9.6.
