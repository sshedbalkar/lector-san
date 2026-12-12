# Context — start here

AI routing map. Code is the source of truth; on conflict, trust code and fix the note.
Writing rule for this folder: [D-019](decisions.md#d-019--context-notes-are-minimal-and-non-redundant).

Oduga, formerly Lector - San (modified version of Lector by QuantEmber; name in `app.name`, D-044): GPL-3.0, offline,
no-network Android TTS reader. `:core` (pure Kotlin) extracts and
segments text; `:app` (Compose) imports via SAF, stores the library, speaks via system TTS. Ships on GitHub Releases (D-039).

## Routes

| Topic | Note |
|---|---|
| Modules, data flow, persistence, threading | [architecture.md](architecture.md) |
| Extraction, cleanup, segmentation, cadence (`:core`) | [modules/core/README.md](modules/core/README.md) |
| Android app overview, manifest, resources | [modules/app/README.md](modules/app/README.md) |
| TTS playback, voices, audio focus | [modules/app/speech.md](modules/app/speech.md) |
| File import, SAF, PDF, size cap, folder scan | [modules/app/io.md](modules/app/io.md) |
| Library catalog, resume, search/sort | [modules/app/data.md](modules/app/data.md) |
| Lock-screen player, media session, notification, playback service, Android Auto | [modules/app/media.md](modules/app/media.md) |
| ReadingSession, ViewModel, screens, pagination, theme | [modules/app/ui.md](modules/app/ui.md) |
| Build, versions, signing, releases | [modules/build-and-release.md](modules/build-and-release.md) |
| Feature → code | [features.md](features.md) |
| Tests | [testing.md](testing.md) |
| Decisions (rules + why) | [decisions.md](decisions.md) |
| Silent-breakage traps | [invariants-and-gotchas.md](invariants-and-gotchas.md) |
| Terms | [glossary.md](glossary.md) |
| Human docs | [../docs/README.md](../docs/README.md) |

## Tree

```
CLAUDE.md                 AI entry → here
context/                  this folder
docs/                     human docs
settings.gradle.kts       :app, :core
gradle/libs.versions.toml version catalog
core/src/{main,test}/kotlin/app/lector/core/
app/src/main/kotlin/app/lector/{MainActivity,ReaderViewModel}.kt, {data,io,media,playback,speech,ui}/
app/src/main/res/         icons, base theme, data_extraction_rules.xml
app/src/test/kotlin/app/lector/data/
fastlane/metadata/android/en-US/   store listing, changelogs/<versionCode>.txt
scripts/                  setup-toolchain.sh, build.sh
fdroid/*.yml              original Lector's F-Droid recipe (reference copy)
.github/workflows/release.yml   tag vX.Y.Z → signed APK on GitHub Releases
```

## Upkeep

Code change → update its note in the same commit. Durable decision → append to `decisions.md`.
New module/feature → add a route here and a row in `features.md`.
