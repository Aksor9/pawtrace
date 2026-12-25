# ADR-014: The document of a group, its password and its QR code

- **Status:** Proposed. No published version writes this document yet, so it can still change without breaking anything.
- **Date:** 2026-12-25

## Context

Two people who go out together want to see the same animals (UJ-06, RF-EXP-02 and RF-EXP-04). One phone has to give the other the private channel, the radio settings and the animals with their collars. It has to work without coverage, from a screen to a camera, and also as a file.

What it carries is a secret: whoever has the key of the channel can see where the animals are. And once people have files of a version of the app, the next ones have to read them.

## Decision

### The document

It is JSON, with an envelope that is the same for every document of the app, backups included:

```json
{"format": "pawtrace-group", "version": 1, "content": { }}
```

| Field of `content` | What it has |
| --- | --- |
| `channel` | Its `name`, its `key` in Base64 and its `hash`, the one that Meshtastic sends with each packet (REV-16) |
| `network` | The `mode` and the `preset` of the group (ADR-013) |
| `species` | Those of the animals, because users can create their own |
| `animals` | `name`, `species`, `color`, `icon`, and the `node` that they wear with its public `nodeKey` |
| `collars` | Optional. For each collar that was set up with the app: whose it is, its own intervals and when it was set up (ADR-016) |

- The photo, the notes and the chip number of an animal stay in the phone of its owner.
- The fields that a reader does not know are ignored. The version only goes up when an older app would understand something wrong, and then that app asks for an update instead of guessing.
- If the hash does not match the name and the key, the document is damaged and nothing is read.

### The password

It is optional, with at least 8 characters. The content is compressed and encrypted with AES-256-GCM, and takes the place of `content` as `sealed`. The name of the format and its version are authenticated too.

The key comes from the password with PBKDF2-HMAC-SHA256, 600,000 iterations and a random salt, as [OWASP recommends](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html). The document says the function and the iterations, so they can go up later. A reader refuses more than 5 million, because a document of somebody else could otherwise hang the phone.

| Option | Why not |
| --- | --- |
| Argon2id | It resists special hardware better, and OWASP puts it first. But neither Java nor Android has it, so it needs native code from a third party |
| Always with a password | In person, from screen to screen, it protects little and makes the exchange slower |

### The QR code

The document is compressed with zlib and written in [Base45](https://www.rfc-editor.org/rfc/rfc9285), after the prefix `PAWTRACE1:`. A QR code has a special mode for the characters of Base45, so nothing is wasted, and the text survives the readers that expect letters.

The app draws up to version 30 of the code, of 137 x 137 squares. In bigger ones, the squares are too small on a phone for the camera of another one. Some 25 animals fit, each with its own key. For more, the app offers the file.

### Links of Meshtastic

The app also reads the links and codes with which the official apps share their channels (`https://meshtastic.org/e/#…`). It takes the first private channel, with its preset, and no animals. It does not read those that have only public channels, or a radio with custom values, because it could not write the same in the nodes. It never writes these links: they carry the key without a password, and the other person would not get the animals.

### Joining

Nothing changes until the user has seen it. The animals of the document are compared with those of the phone:

1. By name, if the one of the phone has no collar or wears one of the group. Two friends can have a dog with the same name, so the name is not enough for the rest.
2. Otherwise by collar.
3. Those that match no other are new.

An animal of the phone never disappears. If its collar is that of another animal of the group, the app says that it is left without one. The channel is saved last, so if something fails before, the phone still hears its own collars.

## Consequences

- A QR code is as good as the key: the app shows it only after the lock of the phone, blocks screenshots and hides it when the user leaves (SDD §15.2). A file cannot be protected like that, so the app offers the password and reminds the user to delete it.
- Leaving a group means creating another channel and writing it in all the nodes. There is no way to take the key back from somebody.
- Whoever joins sees the animals and can ask where they are, but the collars only obey changes from the nodes of their administrators, and their owner says which ones they are (ADR-016).
- CameraX and ZXing are two dependencies more, both under Apache-2.0 and without Google Play Services (ADR-007).
