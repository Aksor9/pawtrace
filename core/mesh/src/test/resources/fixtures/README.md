# Captures

What a node sends to the app in one connection. Each line has the milliseconds since the start and one `FromRadio` message in Base64. Lines with `#` are comments, except `# started`, which gives the time of the first message.

| File | Origin | What it shows |
| --- | --- | --- |
| `walk-2.7.capture` | Simulated | Handshake, node database, and one packet of each kind that the app handles or ignores |
| `history-2.8.capture` | Simulated | The old packets that firmware 2.8 repeats after the handshake |

The captures of real nodes arrive with S4-T07. Before adding one, remove its channel keys: a capture includes the whole configuration of the node.

Never change a capture to make a test pass. If the capture is right, the code is wrong.
