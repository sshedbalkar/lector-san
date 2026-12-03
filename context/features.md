# Features → code

`app/…` = `app/src/main/kotlin/app/lector/…`; `core/…` = `core/src/main/kotlin/app/lector/core/…`.

| Feature | Entry | Support |
|---|---|---|
| Paste / type | `HomeScreen` → `setPastedText` | `Segmenter` |
| Share / text selection | `MainActivity.handleIncomingText` | manifest filters |
| Open file | `openUris` → `openUri` | `DocumentImporter.import` |
| Multi-select → library | `openUris` | `LibraryStore.addDiscovered` |
| Folder scan | `chooseFolder` | `scanFolderRecursive` |
| Plain text formats | `TextExtractor.extract` | `decodeText` |
| Markdown | `MarkdownText.toSpeakable` | — |
| HTML | `TextExtractor.htmlToText` | `decodeEntities` |
| EPUB | `TextExtractor.extractEpub` | — |
| RTF | `TextExtractor.rtfToText` | — |
| PDF | `io/PdfExtractor` | PdfBox |
| Unknown-extension text | `DocumentImporter.import` | `looksLikeText` |
| 40 MB cap | `CappedInputStream` | — |
| Segmentation + highlight | `Segmenter.segment` | `ReaderScreen.highlighted` |
| Pauses | `ReadingCadence` | `SystemTtsEngine.enqueueSentence` |
| Pages, flip, slider, tap-seek | `PagedReader`, `ReaderControls` | `paginate`, `seekTo` |
| Time skip ±5 s / ±10 s / ±1 min | `ReaderControls` → `skipSeconds` | `core/SpeechTimeline` (D-022) |
| Lock-screen player (full controls) | `MainActivity` → `LockScreenPlayer` | `setShowWhenLocked` (D-023) |
| System media controls (lock screen, shade, headset) | `MediaSessionController` | `CoverArt`, `MediaActionReceiver` |
| Play / pause | `playPause` | `SystemTtsEngine` |
| Speed | `setSpeed` | prefs |
| Voice | `VoiceDialog` → `selectVoice` | `loadVoices`, `resolveVoice` |
| Sleep timer | `SleepDialog` → `setSleepTimer` | — |
| Screen on while playing | `ReaderScreen` `DisposableEffect` | — |
| Focus / headphones | `SystemTtsEngine` | — |
| Library, search, sort | `LibraryScreen` | `LibraryStore`, `LibraryView` |
| Recents | `HomeScreen` | `LibraryStore.recents` |
| Resume | `openUri`, `persistResumeNow` | `LibraryStore.saveResume` |
| No-engine notice | `NoEngineNotice` | `EngineStatus.FAILED` |
| Theme | `LectorTheme` | — |
| Privacy guarantees | manifest, `data_extraction_rules.xml` | D-001, D-004 |
| Reproducible build | `app/build.gradle.kts` | D-014 |

**Absent:** OCR, MOBI/AZW, library delete, foreground service, translations, embedded TTS, instrumented tests, CI.
