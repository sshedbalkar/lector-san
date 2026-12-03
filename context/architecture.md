# Architecture

## Modules

| Gradle module | Kind | Depends on | Purpose |
|---|---|---|---|
| `:core` | Kotlin/JVM library (`kotlin.jvm` plugin) | JDK only (+ JUnit for tests) | The reading model: text extraction from bytes, cleanup, sentence segmentation, pause policy. **No Android APIs** → fast, portable unit tests. |
| `:app` | Android application (`com.android.application`, Compose) | `:core`, AndroidX, Compose Material3, coroutines, `documentfile`, PdfBox-Android | Everything platform-specific: SAF file access, PDF, persistence, system TTS, UI. |

Package namespace for code is `app.lector` (`app.lector.core` in `:core`). The installed
`applicationId` is **`io.github.quantember.lector`** — the two intentionally differ (see
[decisions.md](decisions.md) D-012).

## Layering inside `:app`

```
MainActivity ──(intents: SEND / PROCESS_TEXT)──▶ ReaderViewModel ◀── ui/ReaderScreen (Compose)
                                                   │   ▲ StateFlow<ReaderUiState>
             ┌─────────────────┬──────────────────┼───┴──────────────┐
             ▼                 ▼                  ▼                  ▼
      io/DocumentImporter  data/LibraryStore  speech/SpeechEngine  core/Segmenter
      io/PdfExtractor      data/LibraryView   speech/SystemTtsEngine
             │                                    │
             ▼                                    ▼
      core/TextExtractor                    core/ReadingCadence
      core/MarkdownText
```

- **Single Activity, single ViewModel, no navigation library.** Screens are an enum
  (`Screen.HOME | LIBRARY | READER`) in `ReaderUiState`; `ReaderScreen` switches on it.
- **No DI framework.** `ReaderViewModel` constructs its collaborators directly
  (`Segmenter`, `SystemTtsEngine`, `DocumentImporter`, `LibraryStore`).
- **Unidirectional data flow.** The VM exposes one `StateFlow<ReaderUiState>`; UI calls VM
  methods; the VM collects engine/library flows and folds them into state.

## End-to-end flow: open a file and listen

1. User taps *Open file* → `ActivityResultContracts.OpenMultipleDocuments` → `ReaderViewModel.openUris`.
2. One URI → `openUri` → `DocumentImporter.import(uri)` (IO dispatcher):
   size check → `CappedInputStream` (40 MB) → PDF via `PdfExtractor`, known extensions via
   `TextExtractor.extract`, unknown extensions via `looksLikeText` + `decodeText`.
   Several URIs → just added to the library (`LibraryStore.addDiscovered`), Library screen shown.
3. Success → `rememberFile` (persist SAF grant) → `LibraryStore.markOpened` → `setText(text, title, resume)`.
4. `setText` runs `Segmenter.segment` on `Dispatchers.Default` → `Document(rawText, sentences)`;
   state switches to `Screen.READER` at the resume sentence.
5. `PagedReader` measures sentences with `TextMeasurer` and greedily packs them into pages
   (`paginate`, yields every 120 sentences).
6. *Listen* → `playPause` → `SystemTtsEngine.speak(doc, from, rate)`: requests audio focus,
   flushes, enqueues a **window of 6 sentences** each followed by a silent utterance from
   `ReadingCadence`. Each `onDone` posts a refill to the main looper.
7. Engine callbacks update `position` → VM updates `currentSentence/wordStart/wordEnd`,
   persists resume every 10 sentences → UI highlights the sentence (background) and word (bold).
8. Natural end → `finished=true` → resume reset to 0.

## Persistence (all on-device, all excluded from backup)

| What | Where | Written by |
|---|---|---|
| Library catalog (uri, title, format, addedAt, lastOpened) | `filesDir/library.json` (atomic temp+rename) | `LibraryStore.commit` |
| Per-document resume sentence | SharedPreferences `lector_prefs`, key `resume:<uri>` | `LibraryStore.saveResume` |
| Speech speed | `lector_prefs` / `lector.speed` | `ReaderViewModel.setSpeed` |
| Library sort | `lector_prefs` / `lector.librarySort` | `ReaderViewModel.setLibrarySort` |
| Selected voice id | `lector_prefs` / `lector.selectedVoiceId` | `SystemTtsEngine.selectVoice` |
| Current sentence across process death | `SavedStateHandle` / `lector.currentSentence` | `ReaderViewModel` |
| SAF read grants | Android persisted URI permissions | `DocumentImporter.rememberFile/rememberFolder` |

## Threading model

- `DocumentImporter` work: `Dispatchers.IO`. Segmentation: `Dispatchers.Default`.
- `LibraryStore` mutations: guarded by a `Mutex`, gated on a `CompletableDeferred` "ready"
  so writes never race the initial `load()`.
- `SystemTtsEngine`: `speak/stop` on main; TTS callbacks on a binder thread. All playback-window
  mutation is confined to the main looper (`mainHandler.post`), and every callback is checked
  against a **generation token** embedded in the utterance id (`s:<gen>:<index>`, `p:<gen>:<index>`).

## External dependencies (runtime)

Only one third-party, non-AndroidX runtime dependency: **PdfBox-Android** (`com.tom-roush:pdfbox-android`, Apache-2.0).
JSON persistence uses the platform's `org.json`. No Play Services, Firebase, analytics, or network libraries — by rule (D-001, D-002).
