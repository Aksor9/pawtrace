# First test with real nodes (S4-T07)

Checks the connection of the app with a real gateway and a real collar, and records what they send, so that the automatic tests can repeat it. Allow about an hour, most of it waiting.

**You need** a T-Beam Supreme as the gateway, a T1000-E as the collar, an Android phone with [USB debugging](https://developer.android.com/studio/debug/dev-options), and a computer with `adb`. Prepare both nodes as in the [hardware spike](hardware-spike.md#preparation): the same region and the same private channel.

Install the debug build. If the phone has an older one, remove it first:

```bash
adb uninstall org.pawtrace.app
./gradlew :app:installDebug
```

For each step, write what happened in the [table](#results). When something fails, make a capture of it too.

## 1. Connect over Bluetooth

1. Close the Meshtastic app. Open PawTrace and choose **Use my collars**.
2. Search, touch your node and write its PIN.
3. The app has to say **Connected**.
4. In **Animals**, [add one](../user/animals.md) and choose its collar. It appears on the map with its next position.

How long did it take, from touching the node to **Connected**?

## 2. Capture what the nodes send

1. Leave the collar outdoors, with its GPS working.
2. In **More**, open **Diagnostics** and touch **Start the capture**. The app connects again.
3. Wait 10 minutes. Move the collar more than 100 metres at least once.
4. Touch **Stop** and **Save in a file**. Name it `bluetooth.capture`.

The file has no keys, names, messages or places. It does have the numbers of the nodes that yours has heard. Attach it to the pull request or send it in the chat.

## 3. Lose the connection

| Do this | It should |
| --- | --- |
| Walk away from the gateway until the phone loses it, and come back | Say that it is reconnecting, and connect by itself |
| Turn off the Bluetooth of the phone for a minute | Offer to turn it on, and connect by itself after that |
| Restart the gateway | Connect by itself in less than two minutes |
| Turn off the gateway for five minutes | Connect by itself when it is back |

## 4. Two hours in the pocket

Some phones close the apps that work in the background, and an emulator does not show it. Start a new capture, and then an outing with **New outing**. Disconnect the cable, turn off the screen and carry the phone and the gateway with you.

After two hours, open **Diagnostics**. The capture has to be still running: if it is not there, the phone closed the app. Stop it, save it as `pocket.capture`, and write how much battery the phone used. Then finish the outing.

The alerts with the screen off have [their own test](field-alerts.md).

## 5. Connect over Wi-Fi

1. Give the gateway [your Wi-Fi](https://meshtastic.org/docs/configuration/radio/network/). On a node with an ESP32, this turns off its Bluetooth.
2. In **Gateways**, add it by its address.
3. Make another capture of 10 minutes, and name it `wifi.capture`.

## 6. The PIN of the nodes

Only a real node pairs, so nothing else tests this ([ADR-018](../adr/0018-node-bluetooth.md)).

1. Use a node without a screen that still has the PIN of the factory. Its card in **Gateways** has to warn about it.
2. In **More**, **Set up a node**, write its changes. **Bluetooth** has to be in the list. Does the phone still connect after the node restarts?
3. In the Bluetooth settings of Android, forget the node. Connect again from the app. Android should not ask for the PIN. If it does, write that of **Show the PIN**.
4. Reset the node to its factory settings, and forget it in Android. Connect again. The app gives the old PIN and says that it is not right. On the next try, Android has to ask you, and the answer is 123456 again.
5. In the settings, choose **Bluetooth of the new collars**, **Disabled**, and set up a collar. At the end it has to disappear from the Bluetooth search, and still answer in **Who can change the collar**. Turn it on again there.
6. Reset that collar to its factory settings, and set it up again. The app has to say that the collar has lost its configuration and choose its copy. Is everything as before at the end, and is it still the same node? Write down the version of its firmware ([ADR-019](../adr/0019-collar-copy.md)).

## 7. Frame rate of the map

A hundred simulated animals, with their trails. No node is needed.

```bash
adb shell setprop log.tag.PawTraceFps DEBUG
adb shell am force-stop org.pawtrace.app
adb shell am broadcast -n org.pawtrace.app/.debug.DemoReceiver --es scenario herd-100
adb logcat -s PawTraceFps
```

Open the app, and move and zoom the map without stopping for 30 seconds. The last command writes the frames of each second. The target is 60, and never less than 30 (RNF-PERF-03). The debug build is slower than the final one, so a low number means that we have to measure again with an optimised build.

Then go back to the normal demo:

```bash
adb shell setprop log.tag.PawTraceFps INFO
adb shell am broadcast -n org.pawtrace.app/.debug.DemoReceiver --es scenario demo
```

## Results

| | Value |
| --- | --- |
| Phone and Android version | |
| Firmware of the gateway | |
| Firmware of the collar | |

| Step | Result | Notes |
| --- | --- | --- |
| 1. Connected, seconds | | |
| 2. `bluetooth.capture`, messages | | |
| 3. Out of range | | |
| 3. Bluetooth off | | |
| 3. Gateway restarted | | |
| 3. Gateway off for five minutes | | |
| 4. `pocket.capture`, messages, battery used | | |
| 5. `wifi.capture`, messages | | |
| 6. The PIN: it still connects, without asking, after a reset, without Bluetooth | | |
| 7. Frames per second: usual, lowest | | |
