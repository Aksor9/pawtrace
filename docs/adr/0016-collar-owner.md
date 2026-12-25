# ADR-016: The owner of a collar, and what several phones can do with it

- **Status:** Accepted by the owner on 2026-12-25. No published version shares the owner yet, so it can still change without breaking anything.
- **Date:** 2026-12-25

## Context

Two people who go out together see the same animals (ADR-014), and both can want a collar to report more often (SDD §9.8). REV-11 found two problems:

- Each app gives back "the interval that the collar had". If the other app had already made it faster, that is not its own interval, and the collar stays fast until its battery is empty.
- A collar obeys at most three nodes. Nobody saw which ones they were, nor could change them.

A collar only knows public keys and numbers. It does not know who its owner is, or why somebody changed its interval.

## Decision

### Each app takes away only what it wrote

The app stores the intervals that it writes in a collar while it is not in its normal profile. Before each change, it reads the collar:

- To go back, it writes only if the collar still has one of those intervals. If it has others, they are from another phone, which will take them away.
- To go faster, it writes only if the collar is slower than what it wants. So nobody makes slower a search that another one has started.

### The owner says which interval is the good one

That rule is not enough when both overlap. If Luis turns on a search while Marta has the collar in outing mode, what his app reads first is the interval of the outing. When both finish, he would give back that one.

So whoever sets up a collar with the app leaves written, for everyone:

| Data | Why |
| --- | --- |
| The gateway with which it was set up: its number, its name and its public key | It says whose the collar is |
| The intervals of its normal profile | They are the good ones, if the collar is as fast as them, or faster, when an app reads it for the first time |
| When it was set up | Two phones can say different things of the same collar. The last one is good |

They travel in the document of the group and in the backup, as the optional field `collars`. An older app ignores it.

### The administrators

The app reads the list of keys from the collar and shows it, with the name of each node that it knows. Adding and removing go through the same `CommandScheduler` as the other orders, and use two transmissions, because the app reads before it writes.

- **Who changes the list.** The phone of the owner. If nobody has said whose the collar is, any of its administrators.
- **The own node is never removed.** Without it, nobody in this phone could undo the change.
- **Who can be added.** The nodes that the gateway has heard, with a key, that are not collars. Only their number tells apart two with the same name, so the app shows it.
- **The app changes only the keys of the administrators.** The firmware has no order for them alone: they are in `SecurityConfig`, which has to be written whole, next to the key pair of the collar.

What happens with that key pair depends on the firmware, and the app does the same with both: it writes back what it read.

| Firmware | When an administrator reads it | When a change comes without the private key |
| --- | --- | --- |
| Up to 2.7.26 | The answer has the private key | The collar makes another pair, and nobody understands it any more |
| From 2.8.0 | [It leaves the private key out](https://github.com/meshtastic/firmware/blob/v2.8.3.65961e2/src/modules/AdminModule.cpp) | It keeps the pair that it has |

Both changes came together: all the published versions since 2.8.0 have the two. It is also measured with two nodes that run the real firmware, with the three keys ([compatibility matrix](../COMPATIBILITY.md)), and the nightly tests repeat it with each new version.

| Option | Why not |
| --- | --- |
| Only the owner can turn on the search | The one who is closer to the lost animal can be the other one |
| The phones agree through the mesh | It takes airtime from the positions, and does not work when one of them does not hear the other, which is when it matters |
| Always give back the interval of the template | The collar can have another one that its owner chose with another app |

## Consequences

- Two phones can turn on and off the outing and the search in any order, and the collar ends with its own intervals. A test goes through all the orders with two phones.
- This is an agreement between copies of PawTrace, not a lock. For the firmware all the administrators are equal, so another app, or somebody with bad intentions, can change everything. That is why the app says it before adding one.
- Without the data of the owner, for example in a collar that was set up with another app, the case of Luis and Marta still leaves the collar with the interval of the outing.
- If the owner sets up the collar again with other intervals, the group has to be shared again. Until then, the others give back the old ones.
- Up to the firmware 2.7, an app that reads the list receives the private key of the collar, encrypted for its gateway. It stays in the adapter of Meshtastic, and it is never stored nor logged. Any administrator could ask for it already, because that is how that firmware works.
- The app trusts the key that a node says the first time that it is heard, as everywhere else in Meshtastic. Somebody could pretend to be the node of a friend before the friend is heard. Adding the node when both are together makes it difficult.
