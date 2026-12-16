# Technical approach

## Stack

Kotlin 2.0 (K2) · Jetpack Compose with Material 3 · AndroidX Lifecycle (ViewModel)
· Kotlin coroutines & `StateFlow` · Android `TextToSpeech` · Storage Access Framework + `DocumentFile`
· PdfBox-Android · Gradle (Kotlin DSL) with a version catalog · JUnit 4.

Deliberately **not** used: dependency-injection frameworks, navigation libraries, databases, serialization
libraries, network stacks. The app is small enough that direct construction and a single state object are
clearer, and fewer dependencies keeps the F-Droid build simple and auditable.

## Module structure

```
:core  (Kotlin/JVM, no Android)   ← text extraction, cleanup, segmentation, cadence
  ▲
:app   (Android application)      ← SAF import, PDF, persistence, TTS, Compose UI
```

Keeping the reading model in a plain JVM module means the trickiest logic (parsing untrusted documents,
finding sentence boundaries) is tested with fast, deterministic unit tests and cannot accidentally pick
up a platform dependency.

## The text pipeline

```
content:// URI ──DocumentImporter──▶ bytes (≤ 40 MB, enforced on the stream)
     │
     ├─ .pdf ───────────────▶ PdfExtractor (PdfBox, text layer, sorted by position; bold/italic from fonts)
     ├─ known extension ────▶ TextExtractor.extractMarked
     │                          ├─ epub → unzip → container.xml → OPF manifest+spine → htmlToText per chapter
     │                          ├─ html → htmlToText (drop script/style & footnote markers, blocks→newlines, entities)
     │                          ├─ md   → MarkdownText.toSpeakable (strip syntax, keep words)
     │                          ├─ rtf  → strip control words/groups
     │                          └─ other→ decodeText (BOM-aware)
     └─ unknown extension ──▶ looksLikeText ? decodeText : reject
                                   │
                                   ▼
                  EmphasisMarks.parse → text + emphasis spans
                                   │
                                   ▼
                         Segmenter.segment(text) → Document(rawText, sentences[], emphasis[])
```

**Emphasis** (bold, italic, underline, strikethrough) is shown, not spoken. Extractors mark it with
private-use marker characters inside the text, so every cleanup step carries the marks along without
tracking offsets; the marks are moved onto the words they mark before whitespace is tidied, so the plain
text (and every saved position) is exactly what it was without them. Parsing turns them into spans over
the plain text; the reader and the lock-screen player draw them, and pagination measures the same styled
text.

**Segmentation** starts from the ICU/JDK `BreakIterator` (UAX #29), then repairs its common mistake of
splitting after abbreviations: title abbreviations (Dr., Mr., Prof., …) always join the following text;
conditional ones (etc., e.g., p.m., no., …) join only when the next fragment continues the sentence
(lowercase or digit). Merges are capped at 400 characters. Finally, any sentence over 3 800 characters is
split at a word boundary, because Android TTS silently drops text above its 4 000-character limit.
Every sentence keeps absolute character offsets into the original text.

**Defensive parsing.** Documents are untrusted input. All cleanup regular expressions use bounded
repetition so worst-case cost is linear; extremely long Markdown lines skip pair matching entirely; file
size is capped on the stream; EPUB paths are normalised. Timed unit tests guard the linear-time property.

## Speech

`SpeechEngine` is an interface (status, speaking, position, finished, voices, selected voice; speak/stop/
shutdown/selectVoice) so the UI is independent of the engine. `SystemTtsEngine` implements it on Android's
`TextToSpeech`:

- Each sentence is its own utterance, followed by a silent utterance whose length comes from
  `ReadingCadence` (180 ms between sentences, 550 ms at paragraph ends, divided by the speech rate).
- The rate sent to the engine is the app's speed times the user's speech rate from Android's text-to-speech
  settings (or a loaded voice preset's); pitch likewise. Setting a rate on `TextToSpeech` replaces Android's
  for the app, so sending the app speed alone silently ignored the system setting.
- Only six sentences are queued ahead; each completion refills one. This keeps play/seek instant on
  book-length documents (enqueueing everything caused ANRs).
- Utterance ids embed a generation counter; any callback from an older `speak()`/`stop()` is ignored.
  Queue mutation happens only on the main looper.
- Word-level highlighting uses `onRangeStart` where the engine supports it; otherwise sentence-level.
- Audio focus is requested for transient playback. A temporary loss (call, alarm, timer, navigation prompt) pauses
  speech and resumes it when the interruption ends; another player taking focus or unplugging headphones stops it.
- Voices are filtered to installed, offline ones and given stable unique ids (`name|locale`), with
  backward-compatible resolution of older saved ids.
- Android TTS has no pause; pause is stop, and resume restarts the current sentence.
- Time skips (±5 s, ±10 s, ±1 min) are estimated by `SpeechTimeline` from sentence length (~15 characters per
  second at 1×), speech rate and cadence pauses, and land on the nearest sentence start — the engine exposes no
  audio timeline and can only start speaking at an utterance boundary.

## Lock screen and media controls

Two layers, plus a foreground service while playing:

1. **System media controls.** A platform `MediaSession` plus a `MediaStyle` notification gives the standard
   lock-screen / notification-shade player (the surface Spotify uses), headset buttons and Bluetooth controls.
   It shows the title, a generated cover (`CoverArt`), an estimated, seekable progress bar, and — the most
   Android 13+ allows — play/pause, page Back/Next, −10 s and +10 s. Media-session notifications are exempt
   from the notification permission.
2. **Lock-screen player.** While reading aloud, the activity is allowed to show over the keyguard
   (`setShowWhenLocked`). When the phone is locked, it renders only `LockScreenPlayer`: cover, title, page,
   the current sentence, progress bar with elapsed/remaining time, Back / Play-Pause / Next and all six time
   skips. *Unlock* asks the system to unlock (`requestDismissKeyguard`) before the full app returns.

Headset and Bluetooth buttons need one more step: Android routes them to the app it sees playing audio, and
speech is played by the TTS engine's process, not Oduga's. While reading, Oduga therefore loops a silent
`AudioTrack` in its own process (`MediaButtonAnchor`), which makes it the media-button target; it stops with
playback.

Reading on in the background needs a foreground service. Without one, Android counts the app as idle as soon
as the reader leaves the screen (another app, screen off): it freezes the process, the speech engine's
per-word callbacks fill its binder buffer, and the system kills it within about a minute. `PlaybackService`
(type `mediaPlayback`) is therefore in the foreground exactly while playing, showing the media notification
the session already posts; pausing detaches the notification and stops the service.

Progress and seeking use `Timeline`, the same per-sentence time estimates as the time skips.

## Settings

`AppSettings` (theme, text size, pause length, privacy mode, lock-screen player, keep screen on) is a pure data
class that encodes to and decodes from a string map, so persistence rules are unit-tested; unknown or corrupt
stored values fall back to defaults field by field. The ViewModel applies changes immediately: pause length
rescales `ReadingCadence` for the engine and the time estimates; text size re-paginates the reader; theme is
applied at the activity root; privacy mode replaces the title, cover and current sentence on the lock-screen
player and in the media session ("Reading aloud"). The settings screen is a full-screen dialog, so reading
continues underneath.

Voice presets save the voice, pause length, and the speech rate and pitch in effect (plus Android's engine
name) under a name. Apps cannot change Android's text-to-speech settings, so loading a preset applies its
rate and pitch as an in-app override, shown in Settings with a way back to following Android; a different
engine is reported, not switched.

## State & UI

Reading lives in one process-wide `ReadingSession` (engine, open document, library, settings, media
session), so it does not depend on any screen: Android Auto can browse the library and start a book with
the phone app closed. `ReaderViewModel` adds screen-only state and merges both into one immutable
`ReaderUiState` in a `StateFlow`. The UI is a single Compose entry point
(`ReaderScreen`) that switches between Home, Library and Reader based on a `Screen` enum.

The reader paginates at runtime: it measures each sentence with Compose's `TextMeasurer` at the actual
text width and packs sentences greedily into pages that fit the available height. Measuring runs on
background threads (up to four, one `TextMeasurer` each) and only the packing is sequential: a long book is
tens of thousands of measurements, and on the main thread it froze the app until Android killed it. The measurement constants must mirror the render paddings.

Theme: a music-player-style "now playing" look: near-black dark scheme (light mirror on white), one amber
accent, bold sans headings, generated document covers, and a backdrop washed in the document's cover colour.

## Persistence

| Data | Storage | Notes |
|---|---|---|
| Library catalog | `files/library.json` (org.json) | Written atomically (temp file + rename) only on add/open |
| Resume positions | SharedPreferences `lector_prefs`, `resume:<uri>` | Throttled to every 10 sentences while playing; immediate on pause/seek; committed on exit |
| Speed, sort, voice | `lector_prefs` (`lector.speed`, `lector.librarySort`, `lector.selectedVoiceId`) | |
| File/folder access | Persisted SAF URI permissions | |
| Extracted text of slow documents | `cacheDir/text/` (`TextCache`) | Only extractions ≥ 0.5 s; keyed by URI + size + modification time; least recently used dropped past 64 MB; the system may clear it |

Backup and device transfer are disabled for all data domains.

## Platform integration

- Manifest declares only `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK` (install-time, for
  `PlaybackService`, see below). It declares a `<queries>` entry for the TTS service (required on
  Android 11+), and intent filters for `SEND text/plain` and `PROCESS_TEXT`.
- `launchMode="singleTask"`; new shares arrive via `onNewIntent`.
- Keep-screen-on uses the window flag while playing (no `WAKE_LOCK`).

## Known limitations

No OCR; pagination
is recomputed on size changes; UI strings are not externalised for translation.
