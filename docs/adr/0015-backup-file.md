# ADR-015: The file of a backup

- **Status:** Proposed. No published version writes this file yet, so it can still change without breaking anything.
- **Date:** 2026-12-25

## Context

People lose their phones in the mountains and change them at home. RF-EXP-03 asks for a backup that makes another phone work as this one: with the same animals, gateways, rules and map sources, and with the history if the user wants it.

A season with several animals has hundreds of thousands of positions. A phone cannot have them all in memory at once, neither to write them nor to read them. And whoever has the key of the channel can see where the animals are, so a file that anyone can open must not have it.

## Decision

### The file

It is a text file with one JSON document in each line ([JSON Lines](https://jsonlines.org/)). Each document has the envelope of ADR-014, so it says its format and its version, and it can be `sealed` with a password in the same way.

| Line | Format | What it has |
| --- | --- | --- |
| The first one | `pawtrace-backup` | The settings that the user has changed, the species, the animals with their own settings and their collar, whose each collar is (ADR-016), the groups, the gateways, the rules, the zones, the markers, the map sources that the user added, and whether there is a history |
| The rest, with a history | `pawtrace-history` | A `part`, numbered from 1, with some outings, up to 1,000 points of the track of the user or up to 1,000 positions. The last one says that it is the last |

- The app writes and reads one line at a time.
- A file that was cut, or with a line that is missing, repeated or in another order, is damaged. The app reads the whole file before it offers to restore it, so it never discovers it halfway.
- Each line has at most 32 MB, and so does what it takes once decompressed.
- The rules, the zones and the map sources are written as in the database and in the catalogue, so there is only one way to write each of them.
- The fields that a reader does not know are ignored, and the version only goes up when an older app would understand something wrong, as in ADR-014.
- With a password, all the lines share the salt, and so the key: to derive it for each one would take minutes. Each line has its own random nonce, which is what AES-GCM needs.

### What is not in it

| What | Why |
| --- | --- |
| The key of the channel and those of the map sources, without a password | Anyone who finds the file could follow the animals. The app says it before saving |
| Photos and downloaded maps | They are big, and the maps can be downloaded again |
| The PIN of the nodes and the backups of their configuration | They come with S11-T01 and S11-T03, as other fields |
| The log of alerts, commands and packets | It explains what happened in this phone, and nobody needs it in another one |
| Whether the app shows the demo | It says nothing about the animals |

### Restoring

The user sees first when the backup was made, what it has and what this phone loses. Then:

- What has the same identity is replaced, and what is only in this phone stays. So restoring the same file twice changes nothing.
- The settings become those of the backup, also the ones that it does not mention: those go back to their default value.
- An animal keeps its photo if it is still in the phone. A collar goes to the animal that wears it in the backup.
- A gateway to the same address as another one of the phone does not appear twice.
- An outing that was going on when the backup was made ends at that moment.
- An outing brings what the user left out of its numbers (`cut`), but not the numbers. The phone that restores it computes them from the positions.
- The channel is the last thing, as when joining a group.

| Option | Why not |
| --- | --- |
| A copy of the database | It ties the file to one version of the schema, it has data of other people's nodes, and it cannot be joined with what is already in the phone |
| A single JSON document | The history does not fit in memory |
| A ZIP with several files | It is easier to inspect by hand, but there are more ways to be damaged and more to check in a file of somebody else |
| The backup of Android to the cloud | It needs a Google account, and SDD §15.3 leaves the secrets and the history out of it |

## Consequences

- Without a password, a new phone needs the channel from another place: from another phone of the group, or by setting up the nodes again. The app says so before saving and before restoring.
- A forgotten password cannot be recovered.
- The address of a map source goes as the user wrote it. A key written in it, instead of the `{key}` that the app asks for, is also in a backup without a password.
- The app only makes a backup when the user asks for it. Nothing reminds them yet.
- If something fails in the middle of restoring, such as a full disk, what was already restored stays, and the user can restore the same file again.
