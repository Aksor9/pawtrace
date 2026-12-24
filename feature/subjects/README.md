# `:feature:subjects`

Create and edit animals and groups, and assign nodes.

- `list`: the animals with their state. `SubjectsRoute` is what `:app` shows in its tab.
- `edit`: the form of an animal. What the user writes is a `SubjectDraft` of `:core:domain`, which knows its problems and how to become a `Subject`.
- `species`: the editable catalogue of species.

## Behaviour that is easy to break

- The draft survives the end of the process, because choosing a photo opens another app and Android may close this one meanwhile.
- A photo is copied when it is chosen, not when the animal is saved, because the permission to read it is temporary. `SubjectEditor` deletes the copies that no animal uses.
- The problems of the draft appear after the first attempt to save, not while the user is still writing.
- A distance is written in the units of the user and stored in metres.
- The tests of dialogs with a text field use a screen of 320 dp: in a wider one, the windows of Robolectric measure such a dialog for ever.
