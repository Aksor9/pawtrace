# Alerts

The app watches your animals while your node is connected, also with the screen off, and tells you when something happens. Open **More**, **Alerts** to see what is happening now and to choose what it watches.

## What it watches

| Alert | When | From the start |
| --- | --- | --- |
| It goes too far | An animal is farther from you than the limit (300 m). Beyond one and a half times the limit, it is critical | Only in outings |
| No signal | An animal has said nothing for too long. If the silence goes on, it is critical | Only in outings |
| It does not move | An animal has been in the same place for 20 minutes, more than 200 m away from you. It may have lost its collar, or need help | Only in outings |
| No connection with your node | The phone has lost your node for 2 minutes. Without it, no positions arrive | Only in outings |
| Low battery | The battery of a collar reaches 20% | Always |
| It leaves a zone or enters one | An animal crosses the edge of [a zone that you have drawn](zones-and-markers.md) | You can add it |
| It runs for a while | An animal goes faster than 15 km/h for a minute | You can add it |

Turn each one on or off with its switch, or touch it to change its limit, for which animals it is, when it counts and how it tells you. **Add a rule** creates another one, for example a shorter distance for only one of your dogs. The rules that come with the app cannot be deleted, only turned off.

If you leave the limit empty, the rule follows the general settings, and also what each animal has in its own settings.

## How it tells you

- **Information:** a notification without sound.
- **Warning:** a notification with sound.
- **Critical:** a notification with sound, which repeats every minute until you answer.

Touch any of the three to change its sound and vibration in the settings of the phone. There you can also let the critical ones sound in Do Not Disturb.

**Cover the lock screen** makes a critical alert fill the screen even if the phone is locked. Since Android 14, the phone asks you to allow it.

If the phone hides the notifications of the app, the screen of alerts says so at the top.

## Answering

- **Got it:** the app keeps watching, but says nothing else unless it gets worse.
- **Remind me in 10 min:** the same, but it tells you again if it has not ended by then.
- **View on map:** shows where the animal is.
- **Request position:** [asks the collar](search.md) where it is now, without opening the app. The alert of a low battery does not have it, because each position spends some.
- **Turn on search:** a critical alert has it instead of the last one. It opens the map and makes the collar [report more often](search.md#search-mode).

An alert ends by itself, for example when the dog comes back. **Past alerts** keeps when each one started, when you saw it and when it ended.

## Why it does not always tell you at once

- One position alone can be wrong, so the app waits for a second one that says the same, to start and to end an alert.
- A collar that you have just taken out of its box sends one position every 15 minutes while it is still. Until the app knows how often a collar sends them, it waits for 20 minutes without signal before it tells you.
- If the phone does not know where you are, it measures from your node, and the alert says so. If it does not know that either, the alert of distance measures from the marker that you chose for this case, for example the car. Without one, it waits, and the map says "Virtual leash inactive". Touch that text to see what is missing.
- To know that an animal does not move, the app needs positions of the whole time. If its collar was without signal for a while, the 20 minutes start again. While nobody knows where you are, this alert waits.
- If your node loses the connection, the app tells you about the node, and not about each animal.
