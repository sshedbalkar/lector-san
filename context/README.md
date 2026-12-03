# Context — start here

This folder is the **AI-first map of the Lector repository**. Read it before answering
questions about the codebase or making changes. It routes you to the right module,
feature, and file quickly.

> **Source of truth is the code.** These notes summarise and route; when they disagree
> with a source file, the source file wins — and the note should be fixed in the same
> change. Line numbers are deliberately avoided (they rot); symbol names are used instead.

## What Lector is (one paragraph)

Lector is a free (GPL-3.0), offline, **zero-permission** Android text-to-speech reader.
It opens TXT / Markdown / EPUB / PDF / HTML / RTF / other text files (single file, multi-select,
or a whole folder via the Storage Access Framework), or pasted / shared text, splits it into
sentences, paginates it into a book-like reader, and speaks it with the device's own
`TextToSpeech` engine while highlighting the current sentence (and word, when the engine
supports it). It is distributed via F-Droid with reproducible builds.

## Routing table

| If the question is about… | Go to |
|---|---|
| Overall architecture, module boundaries, data flow | [architecture.md](architecture.md) |
| The pure-Kotlin text pipeline (`:core`) — extraction, Markdown/HTML/EPUB cleanup, sentence segmentation, pauses | [modules/core/README.md](modules/core/README.md) |
| The Android app (`:app`) — any of its layers | [modules/app/README.md](modules/app/README.md) |
| ↳ Speech / TTS playback, voices, audio focus | [modules/app/speech.md](modules/app/speech.md) |
| ↳ File import, SAF, PDF, size caps, folder scan | [modules/app/io.md](modules/app/io.md) |
| ↳ Library catalog, resume positions, search/sort | [modules/app/data.md](modules/app/data.md) |
| ↳ ViewModel, UI state, screens, pagination, theme | [modules/app/ui.md](modules/app/ui.md) |
| A user-facing feature ("how does X work / where is X?") | [features.md](features.md) |
| Build, Gradle, signing, F-Droid, release metadata | [modules/build-and-release.md](modules/build-and-release.md) |
| Tests — what exists, where, how to run | [testing.md](testing.md) |
| **Why** something is the way it is; rules you must not break | [decisions.md](decisions.md) (living ADR log) |
| Sharp edges, invariants, known limitations | [invariants-and-gotchas.md](invariants-and-gotchas.md) |
| Terms used throughout | [glossary.md](glossary.md) |
| Human-oriented long-form docs (project, standards, processes, build) | [../docs/README.md](../docs/README.md) |

## Repository at a glance

```
lector-san/
├── CLAUDE.md                 # AI entry point → points here
├── context/                  # THIS folder: routing + decisions log (AI-first)
├── docs/                     # Human-oriented project documentation
├── settings.gradle.kts       # includes :app and :core
├── build.gradle.kts          # root: plugins declared `apply false`
├── gradle.properties         # config cache, build cache, AndroidX
├── gradle/libs.versions.toml # version catalog (shared portfolio catalog — many entries unused)
├── core/                     # :core — pure Kotlin/JVM, no Android
│   └── src/{main,test}/kotlin/app/lector/core/
├── app/                      # :app — Android application (Compose)
│   ├── src/main/kotlin/app/lector/{MainActivity,ReaderViewModel}.kt
│   ├── src/main/kotlin/app/lector/{data,io,speech,ui}/
│   ├── src/main/res/         # launcher icons, base theme, data_extraction_rules.xml
│   └── src/test/kotlin/app/lector/data/LibraryViewTest.kt
├── fastlane/metadata/android/en-US/   # F-Droid store listing + per-versionCode changelogs
├── fdroid/io.github.quantember.lector.yml  # reference copy of the F-Droid build recipe
├── README.md · PRIVACY_POLICY.md · LICENSE (GPL-3.0)
```

## How to keep this folder alive

- Changing behaviour in a module → update that module's note in the same commit.
- Making a durable decision (a rule future changes must respect) → append to
  [decisions.md](decisions.md).
- Adding a module, package, or major feature → add a row to the routing table above and
  to [features.md](features.md).
