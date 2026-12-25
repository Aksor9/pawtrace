# Contributing

Thank you for helping. PawTrace is in early development, so please open an issue before you start anything large.

## Before you write code

1. Read the [software design document](docs/SDD.md) and the [decision records](docs/adr/README.md). They define what the app does and why.
2. Check the [sprint plan](docs/SPRINTS.md) for the task and its dependencies.

## Rules that the build enforces

- Domain modules are pure Kotlin. Features never depend on each other, and only `:app` knows the adapters.
- No Google Play Services, direct or transitive.
- Time comes from the injected `Clock`. Settings and protocol constants are never literals in business code.
- Code is formatted with ktlint, and each module keeps its minimum coverage.

Run `./gradlew spotlessApply` to format and `./gradlew check` before you push.

## Pull requests

- Work on a short branch: `feat/…`, `fix/…` or `chore/…`.
- Write commits in English with [Conventional Commits](https://www.conventionalcommits.org), for example `feat(map): render freshness styles [S3-T03]`.
- Add tests for new logic. Do not disable a failing test.
- Add a decision record if you take an architecture decision that the documents do not cover.
- Justify every new dependency. Its license must be compatible with GPL-3.0.
- `./gradlew :app:licensee` checks the licenses, and the app shows them. If the license asks for the names of its authors, as BSD and MIT do, add its text to `app/src/main/assets/legal/notices/` as `<group>.<artifact>.txt`. A font, an icon or data that is not a library goes in `app/src/main/assets/legal/works.json`. After an update of MapLibre, take [its notices](https://github.com/maplibre/maplibre-native/blob/main/LICENSES.core.md) again.

Contributions are licensed under [GPL-3.0](LICENSE).
