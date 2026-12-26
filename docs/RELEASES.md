# Releases and support

- **Versions** follow [SemVer](https://semver.org). `versionCode` is MAJOR × 10,000 + MINOR × 100 + PATCH, so MINOR and PATCH stay below 100. Both are in `app/version.properties`, and the build checks that they agree.
- **Milestones:** v0.1 internal alpha after sprint 4, v0.5 closed beta after sprint 9, v1.0 after sprint 14. No version has been published yet: the first one is 0.9.0, for testers.
- **Channels:** GitHub Releases with SHA-256 checksums, and F-Droid. Google Play is optional and undecided.
- **Support:** only the latest release gets fixes. Before v1.0, any version may change its data format, and the release notes will say so.
- **Dependencies:** minor and patch updates arrive as grouped pull requests. The Meshtastic SDK and the Kotlin, Gradle, AGP and detekt set are updated deliberately.
- **Signing:** the release key is never stored in the repository.

## Versions for testers

The versions 0.9.x are the beta of 1.0. GitHub marks them as pre-releases, so nobody gets them without looking for them. They have the same `applicationId` and the same key as 1.0, which replaces them without losing the data.

A candidate becomes 1.0.0 when the tests with real hardware pass: [hardware checklist](testing/hardware-checklist.md), [field alerts](testing/field-alerts.md) and [field test 1](testing/field-test-1.md).

Testers tell how it went with the form [*Field test*](https://github.com/Aksor9/pawtrace/issues/new?template=field-test.yml).

## Publish a version

1. In a pull request, change `app/version.properties` and write what is new, for people, in `fastlane/metadata/android/{en-US,es-ES}/changelogs/<code>.txt`. A test checks that both exist and that they fit in F-Droid.
2. When it is in `main` and its checks are green, make the tag:

   ```bash
   git tag v0.9.0 && git push origin v0.9.0
   ```

3. `release.yml` runs all the checks again, those on a phone included. Then it builds, signs and publishes the APK, the AAB, the list of components (SBOM, in the CycloneDX format) and `SHA256SUMS`.

A published version is never replaced. If something is wrong, publish the next one.

## The signing key

Android only updates an app with another one that has the same key. **If the key is lost, nobody can update the app any more**, and everybody has to uninstall it and loses their data. If somebody steals it, they can publish an app that replaces this one. So:

- Only the owner of the project has it. It is a file, with a password.
- There are two copies of the file, in two places that do not break at the same time, such as an encrypted USB stick at home and another one elsewhere. The password is in a password manager, and not with the file.
- GitHub has a copy to sign the releases, as secrets of the environment `release`.

To make it, once:

```bash
keytool -genkeypair -keystore pawtrace-release.keystore -storetype PKCS12 \
  -alias pawtrace -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=PawTrace"
base64 -w0 pawtrace-release.keystore    # on a Mac: base64 -i pawtrace-release.keystore
```

In the settings of the repository, *Environments*, make one with the name `release`, with yourself as the required reviewer, and give it these secrets:

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | What the second command prints |
| `KEYSTORE_PASSWORD` | The password that `keytool` asked for |
| `KEY_ALIAS` | `pawtrace` |

Write the fingerprint of the certificate here after the first release, so that anybody can check the app that they have: `apksigner verify --print-certs pawtrace-0.9.0.apk`.

## The same code gives the same app

`reproducible.yml` builds each version twice, in two folders, and compares the files byte by byte. So anybody can build a tag and check that the published app has nothing else:

```bash
git checkout v0.9.0
./gradlew :app:assembleRelease --no-build-cache
apksigcopier compare pawtrace-0.9.0.apk --unsigned app/build/outputs/apk/release/app-release-unsigned.apk
```

[`apksigcopier`](https://github.com/obfusk/apksigcopier) compares all but the signature. The version of the JDK and of the build tools has to be the same: see `release.yml`.

## F-Droid

F-Droid builds the app from the tag. It reads the texts, the pictures and what is new from `fastlane/metadata/android`. To ask for it the first time, after the first release, open a merge request in [fdroiddata](https://gitlab.com/fdroid/fdroiddata) with [`metadata/org.pawtrace.app.yml`](fdroid/org.pawtrace.app.yml). With `Binaries` and `AllowedAPKSigningKeys`, F-Droid publishes the app with our signature if its build is identical, so people can go from GitHub to F-Droid and back.

## The website

`site.yml` builds the website of [`docs/user/`](user/README.md) in each pull request that touches it, and publishes it from `main`. To turn it on, once, open the settings of the repository, *Pages*, and choose *GitHub Actions* as the source. Its address will be <https://aksor9.github.io/pawtrace/>, and it has the privacy policy that the stores ask for.

To see it in your computer:

```bash
pip install --require-hashes -r docs/site/requirements.txt
mkdocs serve
```
