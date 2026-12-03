# Build & release

Procedures: [../../docs/build.md](../../docs/build.md), [../../docs/processes.md](../../docs/processes.md).

| File | Holds |
|---|---|
| `settings.gradle.kts` | Modules; central repos (`FAIL_ON_PROJECT_REPOS`) |
| `build.gradle.kts` | Plugins `apply false` |
| `gradle/libs.versions.toml` | Versions (AGP 8.7.0, Kotlin 2.0.21, Compose BOM 2024.12.01, PdfBox-Android 2.0.27.0); shared catalog, many entries unused |
| `gradle/wrapper/gradle-wrapper.properties` | Gradle 8.14.3 |
| `gradle.properties` | Build + configuration cache, 2 GB heap |
| `app/build.gradle.kts` | Ids, version, R8, reproducibility (D-014), optional signing (D-015) |
| `app/proguard-rules.pro` | PdfBox JP2 `-dontwarn` |
| `fastlane/metadata/android/en-US/` | Store text, screenshots, `changelogs/<versionCode>.txt` |
| `fdroid/io.github.quantember.lector.yml` | Recipe reference copy (stale: v0.6.0) |

Current: 0.6.6 / versionCode 21. Release conventions: D-016.
