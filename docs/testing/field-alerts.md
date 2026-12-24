# Alerts with the screen off (S8-T06)

Checks that the alerts reach the user when the phone is locked in a pocket, which is when they matter. Each manufacturer closes the apps in the background in its own way, and an emulator does not show it. Do it at least with a **Pixel**, a **Samsung** and a **Xiaomi**. It takes about two hours for each phone, and several phones can do it at the same time if each one has its own gateway.

**You need** a collar, a gateway for each phone, someone to help you, and an open place where you can walk 300 metres away. Do first the [test with real nodes](hardware-checklist.md).

## Prepare the phone

1. Install the app and leave the battery settings of the phone as they are, because most people never change them. Only if something fails, repeat it with the changes of [the last section](#if-something-fails).
2. Take the phone off the charger, with Bluetooth and the location on.
3. In **More**, **Alerts**:
   - turn on **Cover the lock screen**, and allow it if the phone asks;
   - open **It goes too far**, write 50 metres and save.
4. Let the collar send at least 10 positions, with its GPS working, so that the app knows its pace. Write how often they arrive: that is the **interval**.
5. Start an outing with **New outing**. Everything has to be green, except the map if you have none.
6. Lock the phone, put it in a pocket and wait for **30 minutes** without touching it. The savers of battery act after a while, so the test is useless without this wait.

**Do not unlock the phone** between the steps, unless the step says so. When it rings, look at the time of a watch.

## The alerts

An alert is on time if it arrives in less than two intervals after its limit (SDD §16.3). **Past alerts** keeps when the app raised each one, so compare it with the time at which you heard it.

| | Do this | It should |
| --- | --- | --- |
| 1 | Your helper walks 60 metres away with the collar and stops there | Ring once: the animal is far away |
| 2 | Your helper goes on to 100 metres | Ring as critical, light up the screen, and repeat every minute |
| 3 | Touch **Got it** on the lock screen | Go silent |
| 4 | Your helper comes back | Remove the notification |
| 5 | Turn off the collar, and wait for 15 intervals | Ring after 5 intervals: no signal. After 15, ring as critical |
| 6 | Turn on the collar and wait for a position | Remove the notification |
| 7 | Turn off the gateway for 5 minutes, and turn it on again | Ring after 2 minutes: no connection with your node. It must not say that the collar has no signal |
| 8 | Leave the collar on the ground, walk 250 metres away and wait for 25 minutes | Ring after about 20 minutes: it does not move. Before that, it says that the animal is far away: touch **Got it** |
| 9 | Turn on Do Not Disturb, and repeat step 2 | Ring only if you allowed the critical alerts in that mode, in the settings of the phone |

## The savers of battery

Repeat steps 1 and 2 after each of these, always with the wait of 30 minutes.

| | Before the wait |
| --- | --- |
| 10 | Turn on the battery saver of the phone |
| 11 | Remove the app from the recent ones |
| 12 | Restart the phone and unlock it once. Do not open the app |

At the end, finish the outing. Its summary says if the app was closed at some moment, and for how long. It should say nothing, except after step 12.

## If something fails

Write what failed, and repeat that step after changing this in the phone. If it then works, the user guide has to explain it for that manufacturer, and the app should say it by itself.

- **Any phone:** in the settings of the phone, open the app, **Battery**, and choose **Unrestricted**.
- **Samsung:** in the battery settings, add the app to **Never sleeping apps**. See the [help of Samsung](https://www.samsung.com/us/support/answer/ANS00088422/) and [Don't kill my app](https://dontkillmyapp.com/samsung).
- **Xiaomi:** allow the app to start by itself (**Autostart**) and choose **No restrictions** in its battery saver. See the [help of Xiaomi](https://www.mi.com/global/support/faq/details/KA-507608/) and [Don't kill my app](https://dontkillmyapp.com/xiaomi).

If the cause is not clear, repeat the step with a capture running in **Diagnostics**, and keep the file.

## Results

| | Pixel | Samsung | Xiaomi |
| --- | --- | --- | --- |
| Model and Android version | | | |
| Interval of the collar | | | |
| 1. Far away: delay | | | |
| 2. Critical: delay, lights up, repeats | | | |
| 3. **Got it** on the lock screen | | | |
| 4. The notification goes away | | | |
| 5. No signal: delay, critical | | | |
| 6. The notification goes away | | | |
| 7. Only the gateway | | | |
| 8. It does not move: delay | | | |
| 9. Do Not Disturb | | | |
| 10. Battery saver | | | |
| 11. Removed from the recent ones | | | |
| 12. Restarted | | | |
| Time that the app was closed | | | |
| Settings of the phone that had to change | | | |

Each failure becomes a task in [SPRINTS.md](../SPRINTS.md).
