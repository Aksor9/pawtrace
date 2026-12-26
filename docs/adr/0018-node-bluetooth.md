# ADR-018: Bluetooth security of the nodes

- **Status:** Accepted by the owner on 2026-12-26. The answer to the pairing request of Android still needs a test with real nodes (S4-T07).
- **Date:** 2026-12-25

## Context

A node without a screen comes with the [PIN 123456](https://meshtastic.org/docs/configuration/radio/bluetooth/), which is in the documentation of Meshtastic. Whoever comes near a collar with that PIN can connect to it, read the key of the channel and change the node (REV-10). SDD §20.8 asks for a random PIN or for no Bluetooth (RF-PRV-08), and leaves open who gets each one, what happens if the phone loses the PIN, and how a collar without Bluetooth comes back.

## Decision

**A PIN for each node.** When the app sets up a node, it looks at what the node asks:

| The node asks for | What the app does |
| --- | --- |
| The PIN of the factory, or none | Gives it a random one of six digits |
| Another fixed PIN | Leaves it, and the phone learns it |
| One that it shows on its screen, another one each time | Leaves it: nobody else can see it |

The change is in the list that the user reviews, as the others. The PIN of the factory is `factoryPin` in the protocol profile.

**First the phone, then the node.** The phone stores the PIN before it writes it in the node. If it cannot store it, it writes nothing, because nobody could connect to the node again. What the node says when the app reads it is always right, also if another phone has changed it.

**The app answers Android.** When Android asks for the PIN of a node that the phone knows, the app gives it, and the user only writes the PIN of new nodes. If the PIN is wrong, for example because somebody reset the node, the app does not give it again until it restarts, and the user can write it. Android 17 marks [`setPin`](https://developer.android.com/sdk/api_diff/37/changes/android.bluetooth.BluetoothDevice) as deprecated without a replacement. If it stops working, Android asks the user, who can see the PIN in the app.

**The owner can see it.** It is in **Gateways** and in **Who can change the collar**, after the lock of the phone, as the key of the channel. Another phone needs it to connect to the node. It is also in the backups with a password, and never in those without it nor in the document of a group.

**Without Bluetooth, only the collars.** With `prv.nodeBluetooth` = disabled, the app turns off the Bluetooth of a collar at the end of its setup, and only after the collar has obeyed an order by radio. If it does not obey, the Bluetooth stays on, with its own PIN. The node of the user and the repeaters always keep it: the phone talks to the first one through it, and the others may be out of reach by radio.

**It can come back.** The screen of who can change a collar says how its Bluetooth is, and the owner can turn it on and off by radio. It never comes back with the PIN of the factory.

**The warnings.** If the connected node, or a collar that the phone knows about, asks for the PIN of the factory or for none, the app says so where the user can solve it.

| Option | Why not |
| --- | --- |
| The same PIN for all the nodes of the group | Whoever learns one of them has them all |
| A PIN that the user chooses | People choose 000000 or a birthday, and it is one more question in the setup |
| Turn off the Bluetooth of the collar while it is set up | If the radio does not work, only a cable would be left |
| Turn off the Bluetooth of all the nodes | The phone could not talk to its own node |

## Consequences

- Without a backup with a password, a new phone does not know the PINs. The user can see them in the old phone, or reset the node with its buttons.
- A collar without Bluetooth that loses the channel can only be changed with a cable.
- A PIN of six digits keeps away whoever passes by. It does not stop somebody who takes the collar home.
- The simulated nodes and the real firmware for Linux keep the settings, but they have no Bluetooth. The pairing is in the [first test with real nodes](../testing/hardware-checklist.md).
