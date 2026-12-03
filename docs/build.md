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

## Release signing

Signing is optional and driven by a gitignored `keystore.properties` in the repo root:

```properties
storeFile=path/to/release.jks
storePassword=…
keyAlias=…
keyPassword=…
```

If the file exists, `assembleRelease` signs with it; otherwise the release APK is unsigned (so a fresh
clone still builds). Never commit keystores or this file.

## Reproducibility

Release APKs must be byte-for-byte reproducible so F-Droid can verify them:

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
