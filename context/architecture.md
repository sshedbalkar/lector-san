# Architecture

## Modules

| Module | Kind | Depends on | Role |
|---|---|---|---|
| `:core` | Kotlin/JVM | JDK | Bytes → text → `Document` (D-003) |
| `:app` | Android app | `:core`, AndroidX, Compose M3, coroutines, documentfile, PdfBox-Android | Platform: SAF, PDF, persistence, TTS, UI |

Code namespace `app.lector`; applicationId `io.github.sshedbalkar.lectorsan`, debug `….lectorsan.debug` (D-038).

## Layers (`:app`)

```
MainActivity ─intents─▶ ReaderViewModel ◀─ ui/ReaderScreen        Android Auto ─binds─▶ media/LectorMediaService
                          │ screen state + StateFlow<ReaderUiState>                     │ browse (CarBrowseTree)
                          ▼                                                             ▼
                 playback/ReadingSession (process singleton, StateFlow<SessionState>) ◀─┘ session token
     ┌──────────────┬─────┴─────────┬──────────────┬──────────────────────────┐
io/DocumentImporter data/LibraryStore speech/SystemTtsEngine core/Segmenter  media/MediaSessionController
io/PdfExtractor     data/LibraryView  (core/ReadingCadence)                    (lock screen, shade, headset, car)
core/TextExtractor, core/MarkdownText
```

`ReadingSession` (D-042) owns engine, open document, library, settings, sleep timer and the media session for the
whole process, so reading needs no activity (Android Auto can start a book with the app closed). `ReaderViewModel`
adds screen-only state (screen, scans, voice pill, library sort/query) and merges both into `ReaderUiState`; it never
stops playback when cleared. One activity; screens are `enum Screen`; over the keyguard the activity shows
`LockScreenPlayer` instead (D-023). No DI, no navigation library.

## Flow: open → listen

1. Picker (or car browse list) → `ReadingSession.openUri` → `DocumentImporter.import` (IO).
2. Ok → persist grant → `LibraryStore.markOpened` → `setText` → `Segmenter.segment` (Default) → `Screen.READER` at resume.
3. `PagedReader` paginates (emphasis spans included, D-048).
4. `playPause` → `SystemTtsEngine.speak` (windowed queue, D-011).
5. Engine `position` → state → highlight; resume saved every 10 sentences.
6. Natural end → resume reset to 0.

## Persistence

On-device only; backup off (D-004).

| Data | Store | Key/file |
|---|---|---|
| Catalog | file | `filesDir/library.json` (atomic, D-006) |
| Resume | prefs `lector_prefs` | `resume:<uri>` |
| Speed / sort / voice | prefs `lector_prefs` | `lector.speed`, `lector.librarySort`, `lector.selectedVoiceId` |
| Settings (incl. preset rate/pitch override) | prefs `lector_prefs` | `lector.*` (`AppSettings.KEYS`) |
| Voice presets | prefs `lector_prefs` | `lector.voicePresets` (D-050) |
| File access | persisted SAF grants | — |

## Threads

Import: IO. Segmentation: Default. `LibraryStore`: `Mutex` + ready gate. TTS: commands on main,
callbacks on binder → posted to main, generation-checked (D-011).
