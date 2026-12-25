# Range test

How far your node can hear a collar depends on the terrain much more than on the distance. A ridge between both of them is enough to lose it at 300 metres, and with a clear view it can be heard from several kilometres away. The range test shows what happens where you walk.

You do not have to turn anything on: every [outing](outings.md) is a range test. The app keeps how each position was heard, and how far the collar was from you then.

## See the results

- Of the last outing: open **More**, **Diagnostics**, **See the range**.
- Of any other one: open it in **Outings** and touch **Range of the collars**.

| What you see | What it says |
| --- | --- |
| Farthest position heard | The greatest distance between the collar and you when a position arrived |
| Map | A dot in each place, larger if the signal was stronger. Choose between the places where the collar was and those where you were. The one with a ring is the farthest one |
| Strength of the signal (RSSI) | How strong it arrived at each distance, in dBm. The closer to zero, the stronger |
| Signal over the noise (SNR) | How much it stood out over the noise, in dB. LoRa can still be heard some decibels below zero |
| Usual values | The same as the lines of the charts, with numbers |

Only the positions that came straight from the collar count. If another node repeated one, its signal is that of the other node, so the app only says how many there were.

What nobody heard is not there. If there is a hole in the map, the node heard nothing in it, or the collar sent nothing then.

## Make a good test

1. Start an outing with the collar that you want to test. With the outing mode there are more positions.
2. Leave the collar as high as the animal wears it, with somebody or in a safe place, and with a view of the sky. Close to the ground it is heard from less far.
3. Walk away with your node and your phone, also behind a hill and along a ridge.
4. Wait a few minutes in each place, so that some positions arrive, and finish the outing at the end.

If you do not want those kilometres in the totals of the animal, edit the outing and leave the animal out of it. The range test still shows it.
