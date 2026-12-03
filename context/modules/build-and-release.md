# Build & release — routing

Long-form human docs: [../../docs/build.md](../../docs/build.md), [../../docs/processes.md](../../docs/processes.md).

| Concern | File(s) | Key facts |
|---|---|---|
| Module list | `settings.gradle.kts` | `:app`, `:core`; `FAIL_ON_PROJECT_REPOS`; google() content-filtered + mavenCentral. |
| Plugins | `build.gradle.kts` | android.application, kotlin.android, kotlin.jvm, kotlin.compose — all `apply false`. |
| Versions | `gradle/libs.versions.toml` | AGP 8.7.0, Kotlin 2.0.21, Compose BOM 2024.12.01, coroutines 1.9.0, PdfBox-Android 2.0.27.0. Shared "portfolio" catalog: hilt/room/retrofit/billing etc. are declared but **unused** — declaring is harmless, *using* billing/Play would violate D-002. |
| Gradle | `gradle/wrapper/gradle-wrapper.properties` | Gradle 8.14.3. |
| Gradle props | `gradle.properties` | 2 GB heap, build cache, configuration cache, nonTransitiveRClass, official code style. |
| App config | `app/build.gradle.kts` | `applicationId io.github.quantember.lector`, `namespace app.lector`, `versionCode`/`versionName`, R8 minify on release, `vcsInfo.include = false`, `dependenciesInfo` off, optional signing from `keystore.properties`. |
| Shrinker | `app/proguard-rules.pro` | `-dontwarn com.gemalto.jp2.JP2Decoder`. |
| Store listing | `fastlane/metadata/android/en-US/` | `short_description.txt`, `full_description.txt`, `images/`, `changelogs/<versionCode>.txt`. |
| F-Droid recipe | `fdroid/io.github.quantember.lector.yml` | Reference copy; builds `subdir: app` from tag `v<versionName>`; `AutoUpdateMode: Version`, `UpdateCheckMode: Tags`. The copy here still lists only v0.6.0 — the authoritative recipe lives in fdroiddata. |
| Secrets | `.gitignore` | `*.jks`, `*.keystore`, `keystore.properties`, `.env`, `local.properties` are never committed. |

Commands:
```bash
./gradlew :core:test :app:testDebugUnitTest   # unit tests
./gradlew :app:assembleDebug                  # debug APK
./gradlew :app:assembleRelease                # release APK (unsigned unless keystore.properties exists)
```

Current version: **0.6.6 / versionCode 21** (see `app/build.gradle.kts`). Note the jump
14 → 21; versionCodes 15–20 were never published, and a changelog file exists only for published codes.
