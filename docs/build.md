# Build

## Toolchain

| Tool | Version | Where set |
|---|---|---|
| Gradle (wrapper) | 8.14.3 | `gradle/wrapper/gradle-wrapper.properties` |
| Android Gradle Plugin | 8.7.0 | `gradle/libs.versions.toml` |
| Kotlin (+ Compose compiler plugin) | 2.0.21 | `gradle/libs.versions.toml` |
| JDK | 17+ (bytecode target 17) | module build files |
| Android SDK | compileSdk 35, minSdk 26, targetSdk 35 | `app/build.gradle.kts` |
| Compose BOM | 2024.12.01 | `gradle/libs.versions.toml` |

## Prerequisites

Step-by-step terminal guide and helper scripts: [command-line-build.md](command-line-build.md).

- JDK 17 or newer.
- Android SDK with platform 35. Point Gradle at it with `sdk.dir=/path/to/sdk` in a local
  `local.properties` (gitignored) or the `ANDROID_HOME` environment variable.

## Commands

```bash
./gradlew :app:assembleDebug        # debug APK → app/build/outputs/apk/debug/
./gradlew :app:assembleRelease      # release APK → app/build/outputs/apk/release/ (minified with R8)
./gradlew test                      # all JVM unit tests (:core + :app)
./gradlew :core:test                # core tests only
./gradlew :app:installDebug         # install on a connected device
```

Gradle build cache and configuration cache are enabled in `gradle.properties` (2 GB heap).

## Project layout

- `settings.gradle.kts` — includes `:app` and `:core`; repositories are centralised
  (`FAIL_ON_PROJECT_REPOS`), Google's repo content-filtered to `com.android.*`, `com.google.*`, `androidx.*`.
- `build.gradle.kts` — declares plugins with `apply false`.
- `core/build.gradle.kts` — Kotlin JVM library, JVM target 17.
- `app/build.gradle.kts` — Android app; depends on `:core`.
- `gradle/libs.versions.toml` — version catalog shared with other apps; only some entries are used here.

## Signing

<a id="release-signing"></a>Signing is optional and driven by a gitignored `keystore.properties` in the repo root:

```properties
storeFile=path/to/release.jks
storePassword=…
keyAlias=…
keyPassword=…
```

If the file exists, **every local build — debug and release — is signed with it** (D-041); otherwise the
debug APK uses the SDK's debug key and the release APK is unsigned (so a fresh clone still builds). Never
commit keystores or this file.

Switching a device's debug app between the two keys (e.g. first build after adding the file) needs one
uninstall of `….lectorsan.debug`: Android won't update an app signed with a different key. That deletes
the debug app's library and positions; the release app is untouched.

## Releases on GitHub

Pushing a tag `vX.Y.Z` runs [`.github/workflows/release.yml`](../.github/workflows/release.yml)
(D-039, D-052). Before building it checks that the tag matches `versionName`, that `versionCode` is greater
than the previous tag's, and that `changelogs/<versionCode>.txt` exists, is at most 500 characters and ends
with "Still private and offline.". It runs the tests and builds the signed release APK, then checks that the
APK is signed with the release key (its certificate fingerprint is pinned in the workflow), carries the tag's
version, and requests only the two foreground-service permissions. Then it publishes a release with
`oduga-X.Y.Z.apk`, its `.sha256`, and the changelog as the notes. Without the signing secrets it
fails instead of publishing an unsigned APK.

### One-time setup: the release key

Every release must be signed with the **same key**; Android installs an update only over a copy with
the same signature. Lose the key and everyone has to uninstall (losing their library) to get updates.

1. Create the key on your own computer (`keytool` is in the JDK, e.g. `~/.jdks/jdk-21*/bin/`). Pick a
   strong password when asked; it protects both the keystore and the key. The name in `-dname` is
   visible to anyone who inspects the APK.
   ```bash
   keytool -genkeypair -keystore ~/lector-san-release.jks -alias lectorsan \
     -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Lector - San"
   ```
2. **Back it up**: the `.jks` file and its password, somewhere safe outside the repo (e.g. a password
   manager plus an offline copy).
3. Add the four repository secrets (*Settings → Secrets and variables → Actions*), or with `gh` from
   the repo folder; `gh` prompts for values you don't pipe in:
   ```bash
   base64 -w0 ~/lector-san-release.jks | gh secret set RELEASE_KEYSTORE_BASE64
   gh secret set RELEASE_KEYSTORE_PASSWORD     # the password
   gh secret set RELEASE_KEY_ALIAS --body lectorsan
   gh secret set RELEASE_KEY_PASSWORD          # the same password
   ```
4. **Optional: sign release builds on your own computer too.** Releases don't need this; GitHub signs
   them. It is useful to test the real release build on a phone before tagging, or to hand someone an
   APK directly. Create a file named `keystore.properties` in the repo folder with the same password
   and alias you gave GitHub (`storeFile` is the full path to your `.jks` file; replace `<you>` with
   your username):
   ```properties
   storeFile=/home/<you>/lector-san-release.jks
   storePassword=your-password
   keyAlias=lectorsan
   keyPassword=your-password
   ```
   With this file, `scripts/build.sh release` builds `app-release.apk`, signed with your release key:
   it installs on any phone and updates copies installed from GitHub Releases. Without it you get
   `app-release-unsigned.apk`, which Android won't install. The file holds your password in plain
   text; git ignores it (`.gitignore`), so it is never committed, but don't copy it anywhere public.

### Publishing a release

See [processes.md](processes.md#release-process). Watch the build with `gh run watch`; the release
appears at https://github.com/sshedbalkar/lector-san/releases.

## Reproducibility

Release APKs must be byte-for-byte reproducible (so anyone, F-Droid included, can verify them):

- `vcsInfo { include = false }` (release) — otherwise AGP embeds
  `META-INF/version-control-info.textproto`, which differs between builds inside/outside a git checkout.
- `dependenciesInfo { includeInApk = false; includeInBundle = false }` — removes the Play
  dependency-metadata signing block, which F-Droid's scanner rejects.
- Avoid anything time-, path-, or machine-dependent in the build (timestamps, absolute paths,
  non-deterministic codegen).

## Shrinking

Release builds enable R8 minification with `proguard-android-optimize.txt` plus `app/proguard-rules.pro`,
which only silences PdfBox's optional JPEG-2000 decoder reference (`com.gemalto.jp2.JP2Decoder`).
Compose and TTS are covered by AGP defaults.

## Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `SDK location not found` | Create `local.properties` with `sdk.dir` or set `ANDROID_HOME`. |
| R8 missing-class error for `com.gemalto.jp2` | Keep the `-dontwarn` rule in `proguard-rules.pro`. |
| App installs but is silent on Android 11+ | The `<queries>` TTS_SERVICE element must remain in the manifest; also ensure a TTS engine is installed. |
| F-Droid reproducibility mismatch | Check `vcsInfo`/`dependenciesInfo` settings and any new build-environment-dependent inputs. |
