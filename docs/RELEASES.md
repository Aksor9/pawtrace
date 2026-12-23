# Releases and support

- **Versions** follow [SemVer](https://semver.org). `versionCode` is MAJOR × 10,000 + MINOR × 100 + PATCH, so MINOR and PATCH stay below 100.
- **Milestones:** v0.1 internal alpha after sprint 4, v0.5 closed beta after sprint 9, v1.0 after sprint 14.
- **Channels:** GitHub Releases with SHA-256 checksums, and F-Droid. Google Play is optional and undecided.
- **Support:** only the latest release gets fixes. Before v1.0, any version may change its data format, and the release notes will say so.
- **Dependencies:** minor and patch updates arrive as grouped pull requests. The Meshtastic SDK and the Kotlin, Gradle, AGP and detekt set are updated deliberately.
- **Signing:** the release key is never stored in the repository.
