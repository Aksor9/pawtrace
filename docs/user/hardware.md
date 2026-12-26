# What you need

- An Android phone with version 8 or later. It does not need Google services.
- A **collar** for each animal: a small LoRa device with GPS that runs [Meshtastic](https://meshtastic.org).
- A **node of your own**, which you carry. It hears the collars, and it is how the phone talks with them.

Nothing needs a SIM card, a subscription or an account.

> [!IMPORTANT]
> Buy the devices for the radio band of your country: 868 MHz in Europe, 915 MHz in the Americas. The [list of regions of Meshtastic](https://meshtastic.org/docs/configuration/radio/lora/#region) has the rest. A device for another band does not hear yours, and its use can be illegal.

## The collar

We recommend the [SenseCAP T1000-E](https://meshtastic.org/docs/hardware/devices/seeed-studio/sensecap/card-tracker/) for each animal. It has the size of a card, it is closed (IP65, so it stands rain and splashes, but not a swim), it has a battery of 700 mAh and it can ring. It comes assembled: there is nothing to solder.

Put it in a pouch on top of the neck, where it sees the sky. The body of the animal stops the radio, so do not leave it under the neck.

## Your node

We recommend the [LilyGO T-Beam Supreme](https://meshtastic.org/docs/hardware/devices/lilygo/tbeam/?t-beam=supreme). It has its own GPS, which helps when the phone does not know where you are, a screen that shows its PIN, and a holder for a battery that you can change.

- Its battery is a flat top 18650 cell without protection. Those with protection are usually too long for the holder.
- **Never turn it on without its antenna.** The radio can break.
- Carry it high, for example in the top pocket of the backpack, with the antenna upright.

A second T1000-E also works as your node, with less range and without a screen.

## Other devices

The app talks with any node with Meshtastic 2.5 or later. For a model that it does not know, it promises nothing: for example, it does not offer to ring a collar if it does not know that it can. The models that it knows are in the [hardware registry](../hardware-registry.md), and the versions of the firmware that we have tried are in [Compatibility](../COMPATIBILITY.md).

> [!NOTE]
> The tests with real collars come before version 1.0. Until then, what this page says of the devices comes from their makers and from Meshtastic.

## How far it reaches

It depends on what is between the collar and you. In the open, or from one side of a valley to the other, it can be kilometres. In a dense forest or behind a ridge, a few hundred metres. A [range test](range-test.md) tells you how it is where you walk.

If you always walk in the same area, a third node on a high place repeats what the collars say. In **More**, **Set up a node**, choose that it is a repeater.
