# Field test 1 (S9-T05)

Checks in the mountains what no emulator can say: the range, the battery, and whether the app really helps to find an animal. It follows the plan of [§16.3 of the design](../SDD.md#163-field-test-plan). It decides if the app is ready for the closed beta (v0.5).

**You need** a collar for each animal, your node, an Android phone, and a helper for one morning. Do first the [hardware spike](hardware-spike.md), the [test with real nodes](hardware-checklist.md) and the [alerts with the screen off](field-alerts.md). What fails at home also fails in the mountains.

**It takes** one long outing (part 1), one morning with a helper (part 2), and some days in which the collars work alone (part 3). The parts can go in any order. For each step, write what happened in the [results](#results).

> [!IMPORTANT]
> The app is not finished. While you test it, do not let an animal loose where you would not let it loose without a collar.

## Before you leave

1. Both nodes share a **private** channel and the same region, and the collar has the public key of your node as an admin key. The [spike](hardware-spike.md#2-remote-commands-in-the-tracker-role) says how. Without this, the search and outing modes can not work.
2. The collar reports every 60 s and reads its GPS every 30 s, with the smart broadcast off and all the position flags. The [battery part of the spike](hardware-spike.md#6-battery-life) has the command.
3. Charge the phone, your node and the collars to 100 %.
4. [Download the map](../user/offline-maps.md) of the place where you go.
5. Leave the battery settings of the phone as they are, unless the test of the alerts said that you have to change them.

## 1. A long outing

Eight hours with one or two collars. It measures the battery of the phone, and that nothing is lost on the way to the database.

1. In **More**, **Diagnostics**, touch **Start the capture**. Then start a **New outing**, with outing mode off. Write the battery of the phone.
2. Take the phone off the charger and carry it in a pocket with the screen off. Look at the app a few times, as you would do on a normal day.
3. At least once, leave the phone in the car or on a rock and walk away with your node until they lose each other. About 50 metres can be enough. Wait for two minutes, come back, and measure how long the app takes to say **Connected**.
4. At the end, write the battery of the phone, and what its battery settings say that PawTrace has used. Then touch **End outing** and write the numbers of the summary.
5. Stop the capture and save it as `outing.capture`. It has no places, names or keys. The positions inside are counted and compared with the summary: none can be missing. If the capture is not there, the phone closed the app at some moment: write it.

| Measure | It passes if |
| --- | --- |
| Battery of the phone that PawTrace used in 8 hours | 15 % or less |
| Positions of the capture that are not in the app | None |
| Time to connect again | Less than 30 seconds, without touching anything |

## 2. A morning with a helper

Take your node with you, and give the collar to your helper. If the helper has another phone, agree on a time to call each other.

### Find a hidden collar

1. Look away while the helper hides the collar about 300 metres from you, in a place that is not easy to see: behind a rock, under a bush.
2. Open the animal, touch **Turn on search**, and write what the app says that it costs. Measure how long it takes to say **Confirmed**.
3. Touch **Navigate** and follow the arrow. Look at the signal for the last metres, and use **Ring the collar** when you believe that you are close.
4. Write how long you took, how far the app said that you were when you saw it, and from how far you heard it.
5. Touch **Mark as found**. Measure how long the collar takes to go back to its own pace.

Repeat it once in a forest or a ravine. It passes if you find the collar both times with the app alone.

### Outing mode

1. Turn on **Outing mode** for the animal, and start an outing. Write how long the collar was silent, from the last position with the old pace to the first one with the new pace.
2. Walk for 15 minutes. The positions have to arrive about every 30 seconds.
3. Turn on the search, wait until it is confirmed, and turn it off. The collar has to go back to outing mode.
4. End the outing and **lock the phone at once**. Wait for 10 minutes without touching it. When you open the app, the collar has to be back to one position each minute.
5. Do it again, but turn off your node when you end the outing. After about six minutes, the app has to tell you that the collar is out of sync. Turn on your node: the notification has to go away by itself.

### A collar on the ground

1. During an outing, leave the collar on the ground, outdoors, and walk 250 metres away. The app says that the animal is far away: touch **Got it**.
2. Wait for 25 minutes. After about 20, the app has to say that it does not move.
3. Repeat it with the collar on a quiet animal that rests next to you. The app must say nothing.

### Range

Do it twice: along a **valley**, and from a **ridge**. Your helper stays at one point with the collar at the height of a dog, and you walk away with your node.

1. Each 250 metres, stop and wait for two positions in **Navigate**. Write the distance and the two numbers of the signal, such as `-98 dBm, SNR 3.5 dB`.
2. Go on until three positions in a row are missing. Write that distance, and what was between you: trees, a hill, nothing.
3. If the collar is lost, climb to a higher place before you go back, and write if it is heard again. This is what the app advises.

## 3. Battery of the collars

One run for each profile, from 100 % until the collar turns off by itself. If you did them in the [spike](hardware-spike.md#6-battery-life), copy the hours and skip this part.

1. Charge the collar to 100 %, and set the intervals of the profile with the command of the spike. Check that they are still there after a restart.
2. Leave the collar outdoors, where its GPS sees the sky. Indoors it works harder and lasts less.
3. Leave your node close to it, connected to the charger. From time to time, open the app and write the battery of the collar and the hour.
4. Write the hour of its last position.

In the runs of the outing and search profiles, write also what the app said that the battery would last before you turned them on. To see it without changing anything, turn on the mode in the app with the collar in its normal profile, and choose **Not now**. The real time has to be longer than that number, because the app says a minimum.

## Results

| | Value |
| --- | --- |
| Date, place and weather | |
| Phone and Android version | |
| Version of the app | |
| Firmware of your node | |
| Firmware of the collars | |
| Region and radio preset | |

### The long outing

| | Result | Passes |
| --- | --- | --- |
| Collars, and hours | | n/a |
| Battery of the phone, at the start and at the end | | n/a |
| Battery that PawTrace used | | |
| Positions in the summary, and one every how long | | n/a |
| Positions in `outing.capture` that are not in the app | | |
| Seconds to connect again | | |
| How long the app was closed, from the summary | | |

### The morning

| | Result | Passes |
| --- | --- | --- |
| Hidden collar, open ground: minutes, distance when you saw it | | |
| Hidden collar, forest or ravine: minutes, distance when you saw it | | |
| The buzzer is heard from, in metres | | n/a |
| Search: seconds until **Confirmed**, and until it goes back | | n/a |
| Outing mode: seconds of silence after a change | | n/a |
| Outing mode: goes back with the phone locked | | |
| Outing mode: out of sync without your node, and solved after | | |
| Collar on the ground: minutes until the alert | | |
| Resting animal next to you: no alert | | |

### Range

| Distance (m) | Valley: RSSI, SNR | Ridge: RSSI, SNR | Between you |
| --- | --- | --- | --- |
| 250 | | | |
| 500 | | | |
| 750 | | | |
| 1 000 | | | |
| 1 500 | | | |
| 2 000 | | | |
| The last one that is heard | | | |

### Battery of the collars

| Profile | Position | GPS | What the app said (at least) | Real hours |
| --- | --- | --- | --- | --- |
| Normal | 60 s | 30 s | n/a | |
| Outing | 30 s | 15 s | | |
| Search | 15 s | 5 s | | |

## What happens with the results

- The battery and the silence after a restart go to the [hardware registry](../hardware-registry.md), which then can say `verified`.
- The intervals and the limits of the alerts change if the numbers say so (Appendix A of the design).
- Each failure becomes a task in [SPRINTS.md](../SPRINTS.md).
