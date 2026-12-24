# Captures

What a node sends to the app in one connection. Each line has the milliseconds since the start and one `FromRadio` message in Base64. Lines with `#` are comments, except `# started`, which gives the time of the start.

| File | Origin | What it shows |
| --- | --- | --- |
| `walk-2.7.capture` | Simulated | Handshake, node database, and one packet of each kind that the app handles or ignores |
| `history-2.8.capture` | Simulated | The old packets that firmware 2.8 repeats after the handshake |

The captures of real nodes arrive with S4-T07. The app makes them, in **More > Diagnostics** ([how](../../../../../../docs/testing/hardware-checklist.md)). It leaves out the keys, the names, the texts and the places, and it writes two more comments:

- `# 1200 left out, 48 bytes`: a message that could have a secret, such as the network settings.
- `# connected again`: from here on it is another connection, with another handshake.

A capture made in another way includes the whole configuration of the node. Never add one of those.

Never change a capture to make a test pass. If the capture is right, the code is wrong.
