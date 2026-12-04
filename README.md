# Lector - San

**Read any text, PDF or EPUB aloud: free, private, offline.**

Lector - San reads your documents aloud with your device's own text-to-speech voices. Open a file or a
whole folder, paste text, or share text to it from any app. It lays the text out as a paged reader,
highlights the sentence and word being spoken, and keeps reading with the screen off.

Lector - San is a modified version of [Lector](https://github.com/QuantEmber/lector) by QuantEmber,
thank you! It adds time skips, a lock-screen player, headset controls, background playback, a
music-player style interface, settings (theme, text size, pauses, privacy mode) and more.

- [Features](#features)
- [Private by design](#private-by-design)
- [Install](#install)
- [Build](#build)
- [Test](#test)
- [Project layout](#project-layout)
- [Documentation](#documentation)
- [Contributing](#contributing)
- [License](#license)

## Features

### Open anything
- **Formats:** TXT, Markdown, EPUB, PDF (text-based), HTML/XHTML, RTF, CSV/TSV, JSON, XML, logs, and
  text files with an unknown extension (detected by content). UTF-8, UTF-16 and UTF-32.
- **Sources:** open one or several files, scan a whole folder (including subfolders), paste or type
  text, use *Share → Lector - San* from any app, or select text anywhere and pick *Lector - San*
  from the selection menu.
- **Clean reading text:** Markdown formatting marks, HTML entities and EPUB footnote markers are not
  read aloud.
- Files over 40 MB get a clear message instead of a crash.

### Listen
- Paged reader with a "now playing" look: the sentence being read is brightest, sentences still to
  come are dimmed, sentences already read are dimmer, and the spoken word is tinted without moving
  the text.
- Listen/Pause, previous/next page, a scrubber across the whole book, and tap any sentence to read
  from there.
- Time skips: −1 min, −10 s, −5 s, +5 s, +10 s, +1 min (estimated, landing on a sentence start).
- Speed 0.75× to 2× (remembered), sleep timer (5, 15, 30 or 60 minutes).
- Any installed offline voice; the choice is remembered.
- Natural pauses between sentences and paragraphs (short, normal or long).
- Reading position is saved per document and resumed when you reopen it.
- Clear progress while opening ("Reading page 312 of 997…") with Cancel; large books reopen quickly
  because their extracted text is cached on the device.

### Away from the screen
- **Background playback:** keeps reading with the screen off or another app open.
- **Lock-screen player:** cover, title, current sentence, progress, every control including all time
  skips, and *Unlock*.
- **System media controls** on the lock screen and in the notification shade: play/pause, page
  back/next, ±10 s and a seek bar, with a generated cover for each document.
- **Headset and Bluetooth buttons** control Lector - San while it reads.
- Stops on an incoming call, when another app starts playing, or when headphones are unplugged.

### Library
- Remembers every document you open or scan; search (ignores case and accents, any word order) and
  sort by title, last opened, date added or type. The sort order is remembered.
- Home shows your recent documents with "Continue reading".

### Settings
- Theme (system, light, dark), text size (four steps), pause length, voice.
- **Privacy mode:** the lock screen and media controls show "Reading aloud" instead of the title,
  cover and text.
- Lock-screen player on/off; keep the screen on while reading.

## Private by design

- **No network access**: the app cannot connect to the internet.
- **No ads, accounts, analytics or trackers.**
- **No backup**: Android cloud backup and device-to-device transfer are disabled, so your library and
  reading history never leave the device.
- **Speech is generated on the device** by the text-to-speech engine already on your phone.
- **Only two permissions**, `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, granted at
  install with no prompt. They let it keep reading with the screen off and give no access to your data.
- Files and folders are opened through Android's system picker; no storage permission.

See [PRIVACY_POLICY.md](PRIVACY_POLICY.md).

## Install

**Requirements:** Android 8.0 (API 26) or newer, and a text-to-speech engine with at least one voice
(Google Speech Services, SherpaTTS, RHVoice…). Without one, Lector - San offers to install voice data.

Lector - San is not published on an app store; build the APK (below) and install it:

```bash
scripts/build.sh install                       # build the debug APK and install it over USB
# or install an APK you already have:
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

You can also copy the APK to the phone and open it from a file manager (allow *Install unknown apps*).

| Build | App id | Notes |
|---|---|---|
| Debug | `io.github.quantember.lector.san` | Signed with the debug key; installs next to the original Lector. |
| Release | `io.github.quantember.lector` | Same id as the original Lector on F-Droid; uninstall that first (different signing key). Unsigned unless a keystore is configured. |

Uninstalling deletes the library and reading positions (there is no backup by design).
Full guide, including wireless adb and signing a release APK: [docs/install-on-device.md](docs/install-on-device.md).

## Build

**Requirements:** JDK 17–21 (Gradle 8.14 does not run on Java 25+), Android SDK platform 35 and
build-tools 34.0.0, about 2 GB of disk, and network access for the first build only.

Quick start on Linux x86_64:

```bash
git clone https://github.com/sshedbalkar/lector-san.git && cd lector-san
scripts/setup-toolchain.sh      # once: JDK 21 + Android SDK into your home folder, checksum-verified, no sudo
scripts/build.sh                # debug APK → app/build/outputs/apk/debug/app-debug.apk
```

`scripts/build.sh` targets (can be combined, e.g. `scripts/build.sh test debug`):

| Target | Does |
|---|---|
| `debug` (default) | Debug APK |
| `release` | Release APK (R8-minified; signed if `keystore.properties` exists) |
| `test` | All unit tests |
| `all` | Tests, debug and release |
| `install` | Install the debug APK on a connected device |
| `clean` | Remove build outputs |

With Gradle directly (set `sdk.dir` in `local.properties` or `ANDROID_HOME`, and `JAVA_HOME` to a JDK 17–21):

```bash
./gradlew :app:assembleDebug        # debug APK
./gradlew :app:assembleRelease      # release APK → app/build/outputs/apk/release/
./gradlew test                      # all unit tests
```

**Release signing:** create a gitignored `keystore.properties` in the repo root (`storeFile`,
`storePassword`, `keyAlias`, `keyPassword`); without it the release APK is unsigned. Never commit
keystores. Release builds are reproducible byte for byte.

Tech: Kotlin 2.0, Jetpack Compose (Material 3), Gradle 8.14, AGP 8.7; min SDK 26, target SDK 35. The
only third-party runtime dependency is [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android)
(Apache-2.0) for PDF text. Details: [docs/command-line-build.md](docs/command-line-build.md),
[docs/build.md](docs/build.md).

## Test

```bash
scripts/build.sh test               # or ./gradlew test
```

JVM unit tests cover sentence segmentation, text extraction (EPUB, HTML, RTF, encodings), cleanup
(including timed tests against slow regexes), time-skip estimates, settings and library search/sort.
UI, speech and media are checked by hand with the [manual checklist](docs/testing.md#manual-test-checklist-before-a-release).

## Project layout

| Path | Contents |
|---|---|
| `core/` | Pure Kotlin (no Android): text extraction, cleanup, sentence segmentation, timing estimates |
| `app/` | Android app: import, PDF, library, system TTS, media session and playback service, Compose UI |
| `docs/` | Human documentation |
| `context/` | Code map and decision log for maintainers and AI assistants |
| `scripts/` | `setup-toolchain.sh`, `build.sh` |
| `fastlane/` | Store listing text and changelogs |
| `fdroid/` | Reference copy of the F-Droid build recipe |

## Documentation

| Document | Contents |
|---|---|
| [docs/project-overview.md](docs/project-overview.md) | What it is, principles, scope |
| [docs/technical-approach.md](docs/technical-approach.md) | Architecture, text pipeline, speech, media, UI |
| [docs/command-line-build.md](docs/command-line-build.md) | Step-by-step terminal build and troubleshooting |
| [docs/build.md](docs/build.md) | Toolchain, signing, reproducibility |
| [docs/install-on-device.md](docs/install-on-device.md) | Installing on a phone |
| [docs/testing.md](docs/testing.md) | Test suites and manual checklist |
| [docs/standards.md](docs/standards.md) | Coding standards |
| [docs/processes.md](docs/processes.md) | Workflow and releases |
| [context/decisions.md](context/decisions.md) | Decision log |

## Contributing

Contributions are welcome. Please keep to the project's rules: no network access, no new permissions,
free-software dependencies only (F-Droid acceptable), pure Kotlin in `:core`, and reproducible release
builds. Run the tests and the relevant manual checks before opening a pull request; see
[docs/standards.md](docs/standards.md) and [docs/processes.md](docs/processes.md).

## License

[GNU GPL v3.0](LICENSE), the same license as the original Lector.
