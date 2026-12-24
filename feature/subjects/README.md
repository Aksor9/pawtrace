# `:feature:subjects`

Create and edit animals and groups, and assign nodes.

- `list`: the animals with their state, all or those of a group. `SubjectsRoute` is what `:app` shows in its tab.
- `edit`: the form of an animal. What the user writes is a `SubjectDraft` of `:core:domain`, which knows its problems and how to become a `Subject`.
- `species`: the editable catalogue of species.
- `groups` and `archive`: the groups with who is in them, and the animals that are out of the map.
- `nodes`: the nodes that the mesh has brought, and one of them, to assign it or hide it. What they show comes from `NodeDirectory`.

## Behaviour that is easy to break

- The draft survives the end of the process, because choosing a photo opens another app and Android may close this one meanwhile.
- A photo is copied when it is chosen, not when the animal is saved, because the permission to read it is temporary. `SubjectEditor` deletes the copies that no animal uses.
- The collar is part of the draft, so it does not change until the animal is saved. In the screen of a node it changes when the user accepts, because positions go to whoever wears it from that moment.
- The node that the phone is connected to can be worn too, but the lists say what it is, so that nobody chooses it by mistake.
- An archived animal wears nothing: archiving takes its collar off, and the form offers one only after restoring it. It stays in its groups, although their dialog does not show it.
- The problems of the draft appear after the first attempt to save, not while the user is still writing.
- A distance is written in the units of the user and stored in metres.
- The tests of dialogs with a text field use a screen of 320 dp: in a wider one, the windows of Robolectric measure such a dialog for ever.
