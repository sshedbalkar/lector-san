# Oduga — Your offline Reader

**Read any text, PDF or EPUB aloud: free, private, offline.**

Oduga reads your documents aloud with your device's own text-to-speech voices. Open a file or a
whole folder, paste text, or share text to it from any app. It lays the text out as a paged reader,
highlights the sentence and word being spoken, and keeps reading with the screen off.

Oduga (named Lector - San until v0.9.1) is a modified version of [Lector](https://github.com/QuantEmber/lector) by QuantEmber,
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
  text files with an unknown extension (detected by content). UTF-8, UTF-16, UTF-32 and older 8-bit
  encodings (Latin-1, Windows-1252, Romanian Windows-1250).
- **Sources:** open one or several files, scan a whole folder (including subfolders), paste or type
  text, use *Share → Oduga* from any app, or select text anywhere and pick *Oduga*
  from the selection menu.
- **Clean reading text:** Markdown formatting marks, HTML entities and EPUB footnote markers are not
  read aloud. Lines that a text file or PDF wrapped mid-sentence are joined; poems keep their lines.
- **Romance languages:** French, Spanish, Portuguese, Italian, Romanian and Catalan accents, abbreviations
  ("Sr.", "Mme.", "s. XIX"), guillemets and dialogue dashes are read as whole sentences.
- **Formatting kept on screen:** bold, italic, underline and strikethrough show in the reader and on the
  lock-screen player (EPUB, HTML, Markdown, RTF; bold and italic in PDFs).
- Files over 40 MB get a clear message instead of a crash.

### Listen
- Paged reader with a "now playing" look: the sentence being read is brightest, sentences still to
  come are dimmed, sentences already read are dimmer, and the spoken word is tinted without moving
  the text.
- Listen/Pause, previous/next page, a scrubber across the whole book, and tap any sentence to read
  from there.
- Page number, percent read and time left under the scrubber; tap the page number or the percentage
  to jump to any page or percentage.
- Time skips: −1 min, −10 s, −5 s, +5 s, +10 s, +1 min (estimated, landing on a sentence start).
- Reading timer on the Home screen and in the reader: how long you've listened since opening the app
  (00:00, growing to 1:00:00); it stops while paused.
- Speed 0.75× to 2× (remembered), on top of the speech rate and pitch set in Android's text-to-speech
  settings; sleep timer (5, 15, 30 or 60 minutes).
- Any installed offline voice; the choice is remembered.
- Natural pauses between sentences and paragraphs (short, normal or long).
- Reading position is saved per document and resumed when you reopen it.
- Clear progress while opening ("Reading page 312 of 997…") with Cancel; large books reopen quickly
  because their extracted text is cached on the device.

### Away from the screen
- **Background playback:** keeps reading with the screen off or another app open.
- **Lock-screen player:** cover, title, page, percent read, reading timer, current sentence, progress, every control including all time
  skips, and *Unlock*.
- **System media controls** on the lock screen and in the notification shade: play/pause, page
  back/next, ±10 s and a seek bar, with a generated cover for each document.
- **Headset and Bluetooth buttons** control Oduga while it reads.
- **Android Auto:** browse Recent and Library on the car screen, pick a book or ask by voice, and control
  playback; works with the phone app closed. Privacy mode shows only "Continue reading". Installed from
  GitHub? Turn on *Unknown sources* in Android Auto's developer settings once, or it won't list the app.
- Stops on an incoming call, when another app starts playing, or when headphones are unplugged.

### Library
- Remembers every document you open or scan; search (ignores case and accents, any word order) and
  sort by title, last opened, date added or type. The sort order is remembered.
- Home shows your recent documents with "Continue reading".
- Bin button on each row: in Recents it takes the document off Recents (it stays in the Library); in the
  Library it removes the document after asking. The file itself is never deleted.

### Settings
- Theme (system, light, dark), text size (four steps), pause length, voice.
- **Voice presets:** save the voice, pause length, speech rate and pitch under a name; load or delete
  them later.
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

You need an Android phone or tablet running Android 8.0 or newer. Oduga is not in the Play
Store; you download it from this page on GitHub instead. It is free, and you don't need a GitHub account.

### Install on your phone

1. **Open the download page on your phone.** In your phone's browser (Chrome, Firefox, Samsung Internet…),
   go to **https://github.com/sshedbalkar/lector-san/releases/latest**.
2. **Download the app.** Scroll down to **Assets** and tap the file whose name starts with `oduga-`
   and ends in `.apk` (for example `oduga-1.0.0.apk`; releases up to 0.9.1 are named `lector-san-…`).
   Ignore the other files. If the browser
   warns that the file might be harmful, choose **Download anyway**.
3. **Open the file.** Tap the download notification, or open your *Downloads* / *Files* app and tap the file.
4. **Allow the install (first time only).** Android may say that your browser isn't allowed to install
   apps. Tap **Settings**, switch on **Allow from this source**, then go back.
5. **Install.** Tap **Install**. If *Play Protect* says it doesn't recognise the app, tap **More details**
   and then **Install anyway**: it warns about every app that doesn't come from the Play Store.
6. **Open Oduga** from your app list.

### Get voices

Oduga reads with your phone's own text-to-speech voices. Most phones already have them. If it says
*No speech engine found*, tap **Install voice data**, or install *Speech Services by Google* from
the Play Store (or a free engine such as RHVoice or SherpaTTS), then open Oduga again.
Choose a voice in **Settings → Voice**.

### Update to a newer version

Do the same steps again with the newer file. Your library and reading positions are kept. If you'd
rather be told when there's a new version, the free app [Obtainium](https://github.com/ImranR98/Obtainium)
can watch this page for you: add `https://github.com/sshedbalkar/lector-san` in it, and it offers each
update.

### If something goes wrong

| Problem | What to do |
|---|---|
| *App not installed* or *package conflicts* | You have a copy from someone else's build (signed with a different key). Uninstall it first, then install again. |
| The file won't open | Open it from the *Files* / *Downloads* app instead of the browser. |
| No *Allow from this source* switch | Look in *Settings → Apps → Special app access → Install unknown apps* and allow your browser or file manager. |
| No sound | Turn up the media volume, and pick a voice in **Settings → Voice**. |

### Build it yourself

Developers can build the APK (see [Build](#build)) and install it over USB:

```bash
scripts/build.sh install                       # build the debug APK and install it over USB
# or install an APK you already have:
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

You can also copy the APK to the phone and open it from a file manager (allow *Install unknown apps*).

| Build | App id | Notes |
|---|---|---|
| Release | `io.github.sshedbalkar.lectorsan` | The GitHub Releases APK. Built locally it is unsigned unless a keystore is configured. |
| Debug | `io.github.sshedbalkar.lectorsan.debug` | Signed with the release key when `keystore.properties` exists, else your machine's debug key; installs next to the release. |

Both install next to the original Lector. Copies of Oduga from before v0.7.0 used another id and
are a separate app.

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

**Signing:** create a gitignored `keystore.properties` in the repo root (`storeFile`,
`storePassword`, `keyAlias`, `keyPassword`); with it every local build (debug and release) is signed
with that key, without it the release APK is unsigned and debug uses the SDK debug key. Never commit
keystores. Release builds are reproducible byte for byte.

**Publishing a release:** push a tag `vX.Y.Z` matching `versionName`; GitHub Actions tests, builds,
signs and publishes it on the Releases page. One-time key setup: [docs/build.md](docs/build.md#releases-on-github).

Tech: Kotlin 2.0, Jetpack Compose (Material 3), Gradle 8.14, AGP 8.7; min SDK 26, target SDK 35. The
only third-party runtime dependency is [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android)
(Apache-2.0) for PDF text. Details: [docs/command-line-build.md](docs/command-line-build.md),
[docs/build.md](docs/build.md).

## Test

```bash
scripts/build.sh test               # or ./gradlew test
```

JVM unit tests cover sentence segmentation, text extraction (EPUB, HTML, RTF, encodings), cleanup
(including timed tests against slow regexes), time-skip estimates, percent read and go-to input, settings,
library search/sort, and the Android Auto lists and caller check. UI, speech, media and Android Auto playback
are checked by hand with the [manual checklist](docs/testing.md#manual-test-checklist-before-a-release)
(Android Auto: [Desktop Head Unit](docs/testing.md#android-auto-with-the-desktop-head-unit)).

## Project layout

| Path | Contents |
|---|---|
| `core/` | Pure Kotlin (no Android): text extraction, cleanup, sentence segmentation, timing estimates |
| `app/` | Android app: import, PDF, library, system TTS, media session and playback service, Compose UI |
| `docs/` | Human documentation |
| `context/` | Code map and decision log for maintainers and AI assistants |
| `scripts/` | `setup-toolchain.sh`, `build.sh` |
| `fastlane/` | Store listing text and changelogs |
| `fdroid/` | Reference copy of the original Lector's F-Droid recipe |
| `.github/workflows/` | Release workflow (tag → signed APK on GitHub Releases) |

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
