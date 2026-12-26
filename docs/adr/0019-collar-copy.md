# ADR-019: The copy of the configuration of a collar

- **Status:** Accepted by the owner on 2026-12-26.
- **Date:** 2026-12-25

## Context

A collar can lose its configuration: somebody holds its buttons, or an update of its firmware goes wrong. Then it is as when it left the factory. It does not speak in the channel of the group, it obeys nobody, and it has another name. SDD §20.8 asks for a copy of each collar and a guided restoration with the changes in sight (RF-PRV-06). It leaves open what the copy has, how the app recognises the collar, and what happens to what is not in the copy.

A reset can also change the identity of the node. The firmware takes the number of a node from its hardware up to [version 2.7](https://github.com/meshtastic/firmware/blob/master/src/mesh/NodeDB.cpp). In the code of [version 2.8](https://github.com/meshtastic/firmware/blob/develop/src/mesh/NodeDB.cpp) the number comes from its public key, and a full reset creates another key.

## Decision

**What the app writes, and nothing else.** The copy has the name, the administrators, the role, the intervals, the smart broadcast, the data of the positions, the telemetry, the ring, and whether the Bluetooth was on. The rest of the configuration is not read, because the app would have to write back things that it does not understand, and some of them are secrets, as the password of a Wi-Fi network.

**What belongs to the group comes from the group.** The region, the radio and the channel are not in the copy. The restoration takes them from the node of the user, as any setup. The key of the channel is already in the secret store, and it can have changed since the copy.

**The PIN is where it was.** The restoration writes the PIN that the phone already has for that node (ADR-018). If the Bluetooth was off, it goes off again at the end, once the collar has obeyed by radio.

**When it is stored.** After each setup, with what the collar says that it has. Later, when it answers by radio which nodes it obeys or how its Bluetooth is. The faster intervals of an outing or a search never go into the copy, because they last a while. There is one copy of each collar, and the newest wins.

**The assistant offers it.** It is the same assistant as for a new collar (UJ-02), and it shows the same list of changes before it writes anything. If the collar has no region, or obeys none of those that it obeyed, the app says that it has lost its configuration and chooses its copy. A collar from the factory can also take the copy of another one, for when a reset changes its number or a new collar takes the place of one that broke. In that case the user chooses it, because the app cannot know.

**The administrators have three places.** If those of the copy and the node of the user do not fit, the app writes only that of the user, and says it. A collar that does not obey its owner is worse than one that a friend cannot change.

**In every backup.** The copies have no secrets, so they are also in the backups without a password (ADR-015). They are also those of the collars that nobody wears.

| Option | Why not |
| --- | --- |
| The whole configuration, as the node sends it | It has the private key, passwords and fields that this app does not know. Restoring it in another version of the firmware could break the collar |
| The private key too, to keep the identity | It is the secret that proves who the collar is. The app never keeps it, and with the collar in the hand the user can trust a new key |
| Restore without asking | The user could have reset the collar on purpose, to give it to somebody |

## Consequences

- What another app changed in the collar and PawTrace does not manage, such as its lights or its other channels, does not come back.
- A collar that was set up before this version has no copy until it is set up again.
- With firmware 2.8, a collar that was fully reset can be another node for the app. The last step of the assistant gives it to its animal again.
- The simulator has an event, `factory_reset`, to test it without a collar.
