# Build & release

Procedures: [../../docs/command-line-build.md](../../docs/command-line-build.md), [../../docs/install-on-device.md](../../docs/install-on-device.md), [../../docs/build.md](../../docs/build.md), [../../docs/processes.md](../../docs/processes.md).

| File | Holds |
|---|---|
| `settings.gradle.kts` | Modules; central repos (`FAIL_ON_PROJECT_REPOS`) |
| `build.gradle.kts` | Plugins `apply false` |
| `gradle/libs.versions.toml` | Versions (AGP 8.7.0, Kotlin 2.0.21, Compose BOM 2024.12.01, PdfBox-Android 2.0.27.0); shared catalog, many entries unused |
| `gradle/wrapper/gradle-wrapper.properties` | Gradle 8.14.3 |
| `gradle.properties` | Build + configuration cache, 2 GB heap; `app.name`, `app.tagline` (D-044) |
| `app/build.gradle.kts` | Ids (D-038), version, R8, `org/bouncycastle/**` resources excluded (D-046), reproducibility (D-014), optional signing (D-015; with `keystore.properties` debug + release use the release key, D-041) |
| `app/proguard-rules.pro` | PdfBox JP2 `-dontwarn` |
| `scripts/setup-toolchain.sh` | One-time JDK 21 + SDK install to `~` (pinned, checksummed) |
| `scripts/build.sh` | Finds JDK 17–21 + SDK, writes `local.properties`, runs targets |
| `fastlane/metadata/android/en-US/` | Store text (Oduga, credits original; D-030), screenshots (old UI), `changelogs/<versionCode>.txt` |
| `fdroid/io.github.quantember.lector.yml` | Original Lector's recipe, reference copy (stale: v0.6.0) |
| `.github/workflows/release.yml` | Tag `vX.Y.Z` → checks (tag/version/changelog), tests, signed APK, APK checks (pinned key, version, permissions), APK + SHA-256 on GitHub Releases; 4 signing secrets (D-039, D-052) |

Current: 1.1.1 / versionCode 28. Release APK ≈ 3.5 MB (was 7.7 MB before D-046); debug ≈ 15–19 MB (no R8: every library's code unshrunk) — compare release sizes only. Release conventions: D-016.
