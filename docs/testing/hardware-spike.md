# Hardware spike (S0-T09)

Checks how the real trackers behave before the app is designed around them. Allow about an hour at a table, plus the battery runs.

**You need** a SenseCAP T1000-E (tracker), a LilyGO T-Beam Supreme (gateway), a computer with the [Meshtastic CLI](https://meshtastic.org/docs/software/python/cli/) and open sky for the GPS.

> [!WARNING]
> `--info` and `--export-config` print channel keys. Do not paste their output into this file or an issue.

## Preparation

```bash
pip install --upgrade meshtastic
meshtastic --info                                # with each node over USB, note the firmware version
meshtastic --export-config > tracker-backup.yaml # keep it private
```

Give both nodes the same region and the same **private** channel. In the public one, the recent firmware changes a short interval to one hour when the tracker restarts, and the battery test would measure something else ([why](../COMPATIBILITY.md#public-channel)).

With the gateway over USB, set your region, create the key and ask for the address of the channel. The node restarts after each command, so give it some seconds:

```bash
meshtastic --set lora.region EU_868 --ch-set psk random --ch-set module_settings.position_precision 32 --ch-index 0
meshtastic --qr                                  # prints a https://meshtastic.org/e/#... address with the key: keep it private
```

With the tracker over USB, use that address. It replaces the channels and the radio settings of the tracker:

```bash
meshtastic --seturl "https://meshtastic.org/e/#..."
meshtastic --ch-set module_settings.position_precision 32 --ch-index 0
```

Write down the node id of the tracker (`!xxxxxxxx`) and use it as `$TRACKER`. Unless a step says otherwise, run the commands from the computer connected to the **gateway**.

## 1. Buzzer on the bell character

With the tracker over USB:

```bash
meshtastic --set external_notification.enabled true --set external_notification.alert_bell true --set external_notification.alert_bell_buzzer true
```

From the gateway: `meshtastic --dest $TRACKER --sendtext $'\a'`

Does it sound? How long, and from how far away can you hear it?

## 2. Remote commands in the TRACKER role

Add the gateway's public key as an admin key of the tracker ([remote administration](https://meshtastic.org/docs/configuration/remote-admin/)), then with the tracker over USB:

```bash
meshtastic --set device.role TRACKER --set power.is_power_saving false
```

From the gateway, between two position reports:

```bash
meshtastic --dest $TRACKER --get position
meshtastic --dest $TRACKER --set position.position_broadcast_secs 30
```

Try 10 times and count the successes. Repeat with `power.is_power_saving true`.

## 3. Limit on position requests

```bash
meshtastic --dest $TRACKER --request-position
```

Send one request each minute for 10 minutes and note which ones are answered.

The [firmware source](https://github.com/meshtastic/firmware/blob/master/src/modules/PositionModule.cpp), read on 23 December 2026, ignores a request that arrives within **3 minutes** of its last reply, except in the `LOST_AND_FOUND` role. This test confirms whether the installed version does the same.

## 4. Position flags

ALTITUDE, DOP, SATINVIEW, TIMESTAMP, HEADING and SPEED add up to 937 (1 + 8 + 32 + 128 + 256 + 512). With the tracker over USB:

```bash
meshtastic --set position.position_flags 937
```

On the gateway, run `meshtastic --listen --debug` and walk outdoors with the tracker. Which fields arrive, and how large is the payload?

## 5. Bluetooth pairing

For each mode, note whether you can pair and how you would administer the node afterwards:

```bash
meshtastic --set bluetooth.mode RANDOM_PIN
meshtastic --set bluetooth.mode FIXED_PIN --set bluetooth.fixed_pin <six random digits>
meshtastic --set bluetooth.enabled false
```

The T1000-E has no screen, so check whether a random PIN can be read at all.

## 6. Battery life

Charge to 100 %, set the profile, restart the tracker, and check that the interval is still the same with `meshtastic --get position.position_broadcast_secs`. Then leave it outdoors and note the time at which it turns off.

```bash
meshtastic --set position.position_broadcast_smart_enabled false --set position.position_broadcast_secs 60 --set position.gps_update_interval 30
```

| Profile | Report | GPS |
| --- | --- | --- |
| Normal | 60 s | 30 s |
| Outing | 30 s | 15 s |
| Search | 15 s | 5 s |

## Results

| Test | Tracker (firmware: ) | Gateway (firmware: ) | Notes |
| --- | --- | --- | --- |
| 1. Buzzer sounds, seconds, metres | | n/a | |
| 2. Remote commands, power saving off (x/10) | | n/a | |
| 2. Remote commands, power saving on (x/10) | | n/a | |
| 3. Shortest interval that is answered | | n/a | |
| 4. Fields received | | n/a | |
| 4. Payload size (bytes) | | n/a | |
| 5. Random PIN | | | |
| 5. Fixed PIN | | | |
| 5. Bluetooth off | | | |
| 6. Hours, normal | | n/a | |
| 6. Hours, outing | | n/a | |
| 6. Hours, search | | n/a | |

The results feed the hardware registry (S1-T08). Anything that contradicts the SDD becomes a decision record.
