# Feature → code routing

Each feature lists its entry point(s) first, then supporting code. Paths are relative to the repo root;
`app/…` means `app/src/main/kotlin/app/lector/…`, `core/…` means `core/src/main/kotlin/app/lector/core/…`.

| Feature | Entry point | Supporting code | Notes / tests |
|---|---|---|---|
| Paste / type text and listen | `ui/ReaderScreen.kt` `HomeScreen` → `ReaderViewModel.setPastedText` | `core/Segmenter` | Not saved to library. |
| Share to Lector / text-selection "Lector" | `MainActivity.handleIncomingText` | manifest `SEND` + `PROCESS_TEXT` filters | `singleTask`; rotation-safe. |
| Open a single file | `HomeScreen` "Open file" → `ReaderViewModel.openUris` → `openUri` | `io/DocumentImporter.import`, `core/TextExtractor` | [modules/app/io.md](modules/app/io.md) |
| Multi-select files → library | `ReaderViewModel.openUris` (size > 1) | `DocumentImporter.nameOf/isSupported`, `LibraryStore.addDiscovered` | Since v0.6.5. |
| Open folder (recursive scan) | `ReaderViewModel.chooseFolder` | `DocumentImporter.scanFolderRecursive` (depth 8) | Persisted tree grant. |
| Formats: TXT/CSV/TSV/LOG/JSON/XML | `core/TextExtractor.extract` (default branch) | `decodeText` | Read raw. |
| Format: Markdown | `core/MarkdownText.toSpeakable` | — | `TextCleanupTest` (#9). |
| Format: HTML/XHTML | `core/TextExtractor.htmlToText` | `decodeEntities`, footnote regexes | `TextCleanupTest` (#4, #7). |
| Format: EPUB | `core/TextExtractor.extractEpub` | `readZip`, `findOpfPath`, `manifestHrefs`, `spineIdRefs`, `resolveRelative` | `TextExtractorTest`. |
| Format: RTF | `core/TextExtractor.rtfToText` | — | Crude by design. |
| Format: PDF | `io/PdfExtractor` | PdfBox-Android | Text layer only, no OCR. |
| Unknown-extension text files | `DocumentImporter.import` else-branch | `looksLikeText`, `decodeText` | Direct open only. |
| UTF-16/32 (BOM) files | `core/TextExtractor.decodeText` | `hasUnicodeBom` | Since v0.6.5. |
| 40 MB size limit | `DocumentImporter.MAX_BYTES`, `CappedInputStream` | — | Enforced on stream. |
| Sentence segmentation & highlighting | `core/Segmenter.segment` | `ui/ReaderScreen.highlighted`, `SpeechPosition` | `SegmenterTest`. |
| Comfortable pauses | `core/ReadingCadence` | `SystemTtsEngine.enqueueSentence` | Tunable product values. |
| Paged reader + page flip | `ui/ReaderScreen.kt` `PagedReader`, `paginate` | `ReaderControls` Back/Next | Measurement must mirror render. |
| Book-length scrubber | `ReaderControls` `Slider` | `ReaderViewModel.seekTo` | Scrub previews, commit seeks. |
| Tap a sentence to jump | `PagedReader` `clickable` | `seekTo` | |
| Play / pause | `ReaderViewModel.playPause` | `SystemTtsEngine.speak/stop` | Pause = stop + re-speak. |
| Speed (0.75–2×), remembered | `ReaderControls` chips → `setSpeed` | prefs `lector.speed` | Since v0.6.5. |
| Voice selection | `VoiceDialog` → `selectVoice` | `SystemTtsEngine.loadVoices/resolveVoice` | Unique ids (v0.6.3). |
| Sleep timer | `SleepDialog` → `setSleepTimer` | — | 5/15/30/60 min. |
| Keep screen on while playing | `ReaderScreen` `DisposableEffect(isPlaying)` | — | No WakeLock (D-005). |
| Audio focus / headphones unplugged | `SystemTtsEngine` `focusRequest`, `noisyReceiver` | — | Stops, never ducks under. |
| Library (persistent catalog) | `LibraryScreen` | `data/LibraryStore` | [modules/app/data.md](modules/app/data.md) |
| Library search + sort | `LibraryScreen` → `setLibraryQuery/setLibrarySort` | `data/LibraryView.arrange` | `LibraryViewTest`. Since v0.6.6. |
| Recents | `HomeScreen` recents list | `LibraryStore.recents` (12) | |
| Resume where you left off | `ReaderViewModel.openUri` / `persistResumeNow` | `LibraryStore.saveResume/resumeFor` | Throttled every 10 sentences. |
| No TTS engine notice | `HomeScreen` `NoEngineNotice` | `EngineStatus.FAILED` | Links to install voice data. |
| Light/dark "reading room" theme | `ui/Theme.kt` `LectorTheme` | — | Follows system. |
| Privacy: no backup / no permissions / no network | `AndroidManifest.xml`, `res/xml/data_extraction_rules.xml` | — | D-001, D-004. |
| Reproducible F-Droid build | `app/build.gradle.kts` (`vcsInfo`, `dependenciesInfo`) | `fdroid/*.yml`, `fastlane/` | D-014, D-015. |

## Not implemented (often asked)

OCR for scanned PDFs · MOBI/AZW (proprietary, out of scope) · deleting/removing library entries ·
media-session / notification controls & true background service · localisation (strings are inline,
English) · embedded TTS engine (interface ready: `SpeechEngine`) · instrumented UI tests · CI.
