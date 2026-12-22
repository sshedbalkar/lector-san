# Features → code

`app/…` = `app/src/main/kotlin/app/lector/…`; `core/…` = `core/src/main/kotlin/app/lector/core/…`.

| Feature | Entry | Support |
|---|---|---|
| Paste / type | `HomeScreen` → `setPastedText`; text kept in `ReadingSession.pasteDraft` | `Segmenter` |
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
| Loading dialog (open/prepare, progress, Cancel) | `ReadingSession.startLoading` → `LoadingDialog` | `ImportProgress`, `PdfExtractor` `onPage` (D-036) |
| Text cache (fast reopen) | `DocumentImporter.import` | `io/TextCache` (D-036) |
| Romance languages: 8-bit encodings, entities, RTF escapes, NFC, abbreviations, quotes/dialogue | `TextExtractor.extractMarked`, `Segmenter` | `decodeText`, `finish`, `rtfChars` (D-054) |
| Wrapped lines joined, verse kept; source line breaks ignored | `TextExtractor.extractMarked`, `DocumentImporter.import` (PDF) | `LineUnwrap`, `normalizeLineBreaks` (D-053) |
| Tab / odd-space normalisation | `ReadingSession.loadText` | `TextExtractor.normalizeSpaces` |
| Segmentation + highlight | `Segmenter.segment` | `ReaderScreen.highlighted` |
| Bold / italic / underline / strikethrough shown (reader, lock player) | `TextExtractor.extractMarked`, `PdfExtractor` → `EmphasisMarks.parse` | `Document.emphasisOf`, `styledSentence` (D-048) |
| Android speech rate / pitch honoured | `SystemTtsEngine.speak` | `systemSettings`, `ReadingSession.refreshSpeechRate` (D-049) |
| Voice presets (save / load / delete) | Settings → Voice presets | `VoicePresets`, `ReadingSession.applyVoicePreset`, `ReaderViewModel.loadVoicePreset` (D-050) |
| Pauses | `ReadingCadence` | `SystemTtsEngine.enqueueSentence` |
| Pages, flip, slider, tap-seek | `PagedReader`, `ReaderControls` | `paginate`, `seekTo` |
| % read; go to page / percentage | `ReaderControls` page / % label → `GoToDialog` | `progressPercent`, `sentenceForPercent`, `parseInRange` (D-040) |
| Time skip ±5 s / ±10 s / ±1 min | `ReaderControls` → `skipSeconds` | `core/SpeechTimeline` (D-022) |
| Lock-screen player (full controls) | `MainActivity` → `LockScreenPlayer` | `setShowWhenLocked` (D-023) |
| System media controls (lock screen, shade, headset) | `MediaSessionController` | `CoverArt`, `MediaActionReceiver` |
| Android Auto (browse, play, voice search) | `LectorMediaService` | `ReadingSession`, `CarBrowseTree`, `CarCallers` (D-042) |
| Reading on in the background / screen off | `MediaSessionController` → `PlaybackService` | foreground service while playing (D-033) |
| Play / pause | `playPause` | `SystemTtsEngine` |
| Speed | `setSpeed` | prefs |
| App name ("Oduga") and title ("Oduga - Your offline Reader") | `gradle.properties` `app.name`, `app.tagline` | `@string/app_name`, `@string/app_title` (D-044) |
| Credits | Settings → Credits (original app + this version, both linked) | `SettingsScreen` `Credits`, `openUrl` (D-028, D-029) |
| Settings (gear) | `SettingsButton` → `SettingsScreen` | `AppSettings`, `updateSettings` (D-025) |
| Voice | Settings → `VoiceDialog` → `selectVoice` | `loadVoices`, `resolveVoice` |
| Theme, text size, pause length | Settings | `LectorTheme(darkTheme)`, `TextSize`, `ReadingCadence.scaled` |
| Privacy mode (lock screen) | Settings | `PrivacyMode`, `mediaSnapshot`, `LockScreenPlayer` |
| Sleep timer | `SleepDialog` → `setSleepTimer` | — |
| Reading-time timer (Home greeting row, reader header, lock player) | `ReadingTimer` (ticks 1 s) | `SessionState.readingClock` ← `engine.speaking`, `ReadingClock` (D-045) |
| Screen on while playing | `MainActivity.updateKeepScreenOn` | setting `keepScreenOn` |
| Focus / headphones; resume after call/alarm | `SystemTtsEngine.onFocusChange` | `ReadingSession.resumeAfterInterruption` |
| Library, search, sort | `LibraryScreen` | `LibraryStore`, `LibraryView` |
| Remove from Recents / library | `EntryRow` bin (Recents: at once; Library: `RemoveEntryDialog`) | `ReadingSession.removeFromLibrary` / `removeFromRecents` (D-051) |
| Recents | `HomeScreen` → `RecentList` (fills height, D-031) | `LibraryStore.recents` |
| Resume | `openUri`, `persistResumeNow`; first open of an older-format position → `resumeSentence` (`ResumeRemap`, D-047, D-053) | `LibraryStore.saveResume`, `resumeFormat` |
| No-engine notice | `NoEngineNotice` | `EngineStatus.FAILED` |
| Theme | `LectorTheme` | — |
| Privacy guarantees | manifest, `data_extraction_rules.xml` | D-001, D-004 |
| Reproducible build | `app/build.gradle.kts` | D-014 |

**Absent:** OCR, MOBI/AZW, translations, embedded TTS, instrumented tests, CI.
