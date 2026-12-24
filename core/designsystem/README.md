# `:core:designsystem`

Theme, typography, colours, base components and icons (SDD §14.4).

- `theme`: `PawTraceTheme(mode)` with the light, dark, high-contrast and night themes. `PaletteTest` checks the WCAG contrast of every pair of colours, and that the night theme has nothing but dim red.
- `component`: `StatusChip`, `SubjectRow`, `SubjectAvatar`, `Problem`, `FreshnessBadge`, `BigNumber`, `ActionButtonLarge`, `EmptyState`, `ErrorState` and `SkeletonList`. No state depends on its colour alone.
- `format`: texts that several screens share, such as the age of a position and the message of each `AppError`.

## Screenshots

Every component has two reference images in `src/test/screenshots/`: one in English and one in Spanish with the font at 200 %. Each image has the four themes. `check` compares them. After an intended change:

```bash
./gradlew :core:designsystem:recordRoborazziDebug
```

Look at the new images before you commit them.

## Icons

`SubjectIcons` has the pictures for the animals. Where they come from, and how to add one, is in [ICONS.md](ICONS.md).
