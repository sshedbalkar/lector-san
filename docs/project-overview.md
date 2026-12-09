# Project overview

## What Lector - San is

Lector - San is an Android app that **reads documents aloud** using the text-to-speech (TTS) voices already
installed on the device. Open a TXT, Markdown, EPUB, PDF, HTML, RTF or other text file — one file,
several at once, or a whole folder — or paste text, or share text to Lector - San from any app. Lector - San turns
it into a clean, paged reader and speaks it, highlighting the current sentence (and word, where the
engine supports it).

- **Name:** this version is **Lector - San**, a modified version of Lector by QuantEmber
  (github.com/QuantEmber/lector); the name is set in one place (`lector.appName` in `gradle.properties`)
- **License:** GNU GPL v3.0
- **Distribution:** signed APKs on GitHub Releases (reproducible builds); application id
  `io.github.sshedbalkar.lectorsan`
- **Platform:** Android 8.0+ (minSdk 26), targets Android 15 (SDK 35)
- **Current version:** 0.9.1 (versionCode 25)

## Who it's for

People who prefer or need to listen: commuters, people with dyslexia or low vision, language learners,
and anyone turning an ebook or article into an audiobook — without giving up privacy. The reading
cadence (pauses between sentences and paragraphs) and the typography (generous line height, the sentence being read brightest, sentences still to come dimmed, sentences already read dimmer; the spoken word tinted without moving the text) are
tuned for following along with the highlight.

## Principles

1. **Private by design.** No accounts, ads, analytics, trackers or network access; no Android permissions
   beyond the two a media-playback foreground service needs (reading on with the screen off).
   Nothing the user reads leaves the device — including via Android's backup.
2. **Free and open source.** GPL-3.0; only FOSS dependencies so it qualifies for F-Droid.
3. **Offline first.** Only offline TTS voices are offered.
4. **Verifiable.** Release builds are reproducible byte-for-byte.
5. **Comfortable listening.** Correct sentence boundaries (no "Dr." stutters), sensible pauses, no
   markup read aloud ("asterisk asterisk"), no footnote numbers glued into sentences.
6. **Robust on real files.** Large books, odd encodings (UTF-16/32), hostile or malformed input must
   not hang or crash the app.

## Features

- Formats: TXT, Markdown, EPUB, PDF (text layer), HTML/XHTML, RTF, CSV/TSV, LOG, JSON, XML, and any
  other file that looks like text. 40 MB limit per file.
- Sources: file picker (single or multi-select), folder scan (recursive, up to 8 levels), paste box,
  Android share sheet, text-selection toolbar.
- Library: remembers every scanned/opened document; search (accent- and case-insensitive) and sort by
  title, last opened, date added, or type; Recents on the home screen.
- Reader: book-like pages, page flip, book-length scrubber, page · % read · time left (tap page or % to jump there), time skips (±5 s, ±10 s, ±1 min), tap a sentence to jump, sentence + word
  highlight, resume where you left off in every document.
- Android Auto: browse Recent / Library, play, voice search, controls; follows privacy mode.
- Lock screen: a Spotify-style player (cover, title, page, current sentence, progress bar, Back / Play-Pause / Next,
  ±5 s, ±10 s, ±1 min) when you lock the phone while Lector - San is reading, and standard media controls (lock screen,
  notification shade, headset) whenever a document is open.
- Playback: speeds 0.75×–2× (remembered), voice choice, sleep timer, keeps the screen on while playing,
  pauses for calls, alarms and timers and resumes afterwards, stops for other audio, stops when headphones are unplugged.
- Settings (gear icon): voice, text size, pauses between sentences, theme (system/light/dark), lock-screen player
  on/off, privacy mode (hides what you're reading on the lock screen), keep screen on while reading.
- Light and dark "reading room" theme.

## Out of scope / not yet implemented

OCR for scanned PDFs; MOBI/AZW (proprietary formats); removing library entries; translations (UI is English); an embedded TTS engine (the code has an
abstraction ready for one).

## Version history (published)

Releases up to 0.6.6 were published as the original Lector; Lector - San continues from 0.6.6.

| Version | versionCode | Highlights |
|---|---|---|
| 0.6.0 | 9 | Paged reader, persistent library with folder scan, recents & resume, PDF, sleep timer |
| 0.6.1 | 10 | Reproducible builds |
| 0.6.2 | 11 | Removed Play dependency-metadata blob from APK |
| 0.6.3 | 12 | Fix crash with duplicate system voice names |
| 0.6.4 | 13 | Store listing names "text to speech (TTS)" explicitly |
| 0.6.5 | 14 | Multi-select, remembered speed, keep screen on, backup disabled, atomic library save, UTF-16/32, size cap for all files |
| 0.6.6 | 21 | Library search & sort; Markdown syntax, numeric entities and footnote markers no longer read aloud |

Full per-release notes: `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
