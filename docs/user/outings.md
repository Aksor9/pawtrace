# Outings

An outing goes from the moment you leave until you come back. While it lasts, the app:

- keeps receiving positions with the screen off, and shows a notification that says so;
- turns on the alerts that are only for outings, such as an animal that goes too far;
- writes down how far each animal goes, and where you walk. That stays in your phone.

There can only be one at a time.

## Before you leave

Touch **New outing**, on the map or in **Outings**. Choose who goes: the app proposes the animals that wear a collar. Then look at the list, where each thing has its own mark:

| Mark | Meaning |
| --- | --- |
| Circle with a tick | Ready |
| Triangle | It works, but read the warning |
| Circle with a cross | Something is missing, and the button next to it takes you to solve it |

| What it looks at | Ready when |
| --- | --- |
| GPS of each collar | It has sent a recent position, with an error that is not too large |
| Battery of each collar | It is above the limit of its alert |
| Your node | It is connected and has battery |
| Map | You have downloaded one of the place where you are now. The app does not know where you go, so check it if you are still at home |
| Your location | The phone gives it to the app |
| Alerts | The phone lets the app show notifications |

If a collar works but its GPS does not know where it is, leave it outdoors for a few minutes, with a clear view of the sky. This is normal if it has been indoors or off. The list says when it knew it for the last time.

Nothing of this stops you: if something is missing, the button says **Start anyway**.

### Outing mode

Under each animal that goes there is **Outing mode**. With it, the collar reports its position every 30 seconds during the outing, instead of every minute. You see sooner that an animal goes away, and the distances are closer to the real ones. When the outing ends, the collar goes back to its own pace.

It costs radio and battery, so it is off until you turn it on, and the app says before how much. You choose it for each animal, and the app remembers it for the next outings. It is also in the settings of the animal, and you can change it in the middle of an outing.

The collar needs a private channel. If the switch is off and you cannot touch it, the text next to it says so.

The name is optional. If you have already been walking for a while, write how many minutes the outing should include, up to 60. It never takes those of the previous outing.

The first time, Android asks if the app can send notifications. Without them the outing works, but you would not see the alerts with the screen off.

## During the outing

The map shows how long it lasts. Touch it to open the outing, where **How it goes** shows the summary until now. The list of animals on the map also says how far each one has gone, at least, and changes with each position.

If the phone closes the app or runs out of battery, the outing goes on when the app opens again, with the same node. The summary says for how long it was closed. Since Android 14, the app only knows where you walk again when you open it.

## When you come back

In **Outings**, touch **End outing**. The app then shows the summary:

- **Distance:** at least what the animal has covered. The app measures in a straight line from one position to the next one, so the real distance is longer. Positions with a big error and impossible jumps do not count.
- **Farthest from you:** the greatest distance between the animal and you. It needs your location.
- **Moving, speeds, climb and altitude:** what the positions allow to know. The altitude is only there if the collar sends it, or if you have a relief map of the place. With the map, the climb is better.
- **You:** the same about your own walk.
- **Positions:** how many have arrived, how often and how much of the outing they cover. With few of them, the distance says little.
- **Alerts** of the outing.

The map above has everybody's route in their colour, and yours in grey. A dashed line means that nothing arrived in between, so nobody knows the way.

**Side by side** puts the same numbers in a table, to compare the animals with each other and with you.

If an animal was in outing mode, its collar still has to hear that it can go back to its own pace. Leave your node on for a few minutes, close to the collar. The app goes on even if you lock the phone, and a notification tells you if the collar does not confirm it.

### The route of each one

Touch an animal, or your own card, to see:

- **The altitude and the speed** along the outing. Put a finger on a chart or move the bar below. A dot shows on the map where it was at that moment, and the numbers change with it. The charts are cut where nothing arrived.
- **The time of each kilometre**, or of each mile if you use them.

### See it again

Touch **Replay the outing** to see how it went. Touch **Play**, or move the bar to any moment. **Slower** and **Faster** change the speed: with 60×, a minute of the outing takes one second. The app remembers the speed that you like.

Each animal is where the app knew it to be at that moment, with the age that its position had then. It does not move between two positions, because nobody knows what it did there. Below the map you can read the same for each one: how old its position was, how far it had gone and how far from you it was. Turn off the box of an animal to take it off the map.

To see only a part of the outing, go to the moment where it starts and touch **From here**. Then go to where it ends and touch **Until here**. **Export the positions** saves only that part.

### How far each collar was heard

**Range of the collars** shows from how far your node heard each one, and how well. See [Range test](range-test.md).

## Correct the numbers

Touch **Edit the outing** in the summary to change its name, write notes or say what counts:

- **Minutes at the start and at the end** that were not part of the walk, such as those in the car.
- **Who counts.** Leave out an animal if its collar was not on it.

The app works out the numbers again. The positions stay, so you can undo it later.

## Take it to another app

At the end of the summary, touch **Export the positions**. Choose all the animals or one, and the kind of file:

| Kind | For | What it has |
| --- | --- | --- |
| GPX | GPS devices, hiking apps and sports apps | The route as the map draws it. It is cut where nobody knows the way |
| GeoJSON | Maps on the web and geographic programs | The same route |
| CSV | Spreadsheets | Every position with its data, also those that the map leaves out because they cannot be true |

To save everything that is stored about an animal, and not only one outing, go to **More**, **Share and backups**, **Export positions**.

Whoever has the file can see where your animals have been. If the outing starts at home, that includes your home.

## Show it to others

At the end of the summary, touch **Share as an image**. The image has the routes and the main numbers of each one. It does not say where it was: you only see the shape of the routes. If you want the map in it, turn on **Show the map**. The name of the outing is always there, so change it before if it gives the place away.

Save the image where you want, and then touch **Send it** to send it with another app.

## What each animal has done

Open the sheet of an animal, with **Details** on the map, and choose **Activity**:

- **By week, month or year:** how far it went, how long it was moving, how much it climbed and in how many outings. Touch a bar of the chart or use the arrows to see another period.
- **Records:** its longest outing, the one with the most climb, its top speed and the farthest that it was from you. Touch one to open that outing.
- **All the outings** of the animal.

Only the outings that have ended count, and those where you left it out do not. An outing with few positions has a note, because its numbers can be very different from the real ones.

## Past outings

They stay in the list until you delete them. Deleting one also deletes its positions, where you walked and its alerts. Its distance is no longer in the totals of the animals.
