# `app` UI layer — ViewModel, screens, theme

Files: `app/src/main/kotlin/app/lector/ReaderViewModel.kt`, `ui/ReaderScreen.kt`, `ui/Theme.kt`

## ReaderViewModel (`AndroidViewModel` + `SavedStateHandle`)

State: `ReaderUiState` (single immutable data class in a `MutableStateFlow`):
`screen, document, title, engineStatus, isPlaying, currentSentence, wordStart, wordEnd, speed,
voices, selectedVoiceId, library, recents, scanning, scanMessage, busy, importError, sleepMinutes,
librarySort, libraryQuery` + derived `engineReady`, `shownLibrary`.

| Public method | Effect |
|---|---|
| `setPastedText(text)` | Segment and read; `currentUri = null` (not a library entry). |
| `openUri(uri)` | Import → remember grant → `markOpened` → read from saved resume. Errors → `importError`. |
| `openUris(uris)` | 0: nothing · 1: `openUri` · many: add supported ones to library, show Library with "Added N… Skipped M…". |
| `chooseFolder(treeUri)` | Persist grant, scan recursively, add to library, show Library. |
| `showLibrary()` / `showHome()` | Stop speech, switch screen, clear document. |
| `playPause()` | Stop (+ persist resume) or `engine.speak` from current sentence. |
| `seekTo(i)` / `skip(delta)` | Clamp, restart speech if playing, persist resume immediately. |
| `setSpeed(f)` | Persist `lector.speed`; restart speech at current sentence if playing. Stored value clamped 0.5–3.0 on load. |
| `setSleepTimer(min)` | Coroutine delay → stop + persist; 0 = off. |
| `setLibrarySort` / `setLibraryQuery` | Sort persisted; query not. |
| `selectVoice(id?)` | Delegates to engine. |

Resume persistence: throttled to every `RESUME_STEP = 10` sentences during playback; immediate on
pause/seek/sleep; `flush = true` in `onCleared`. Natural finish resets resume to 0.

## ReaderScreen.kt (Compose)

- `ReaderScreen(viewModel)` — `Scaffold`; top bar on HOME/LIBRARY only; `ReaderControls` as
  bottom bar on READER. Dialogs: `VoiceDialog`, `SleepDialog`, import-error `AlertDialog`.
- **Keep screen on** only while `isPlaying` via `view.keepScreenOn` in a `DisposableEffect` —
  a window flag, not a `WakeLock`, so no permission is needed (D-005).
- File pickers: `OpenMultipleDocuments` (`*/*`) and `OpenDocumentTree`.
- `PagedReader` + `paginate(...)`: greedy page packing with `TextMeasurer`; measurement mirrors
  render padding (8 dp horizontal, 4 dp vertical per sentence, 20 dp paragraph gap, 6 dp otherwise).
  **If you change sentence padding/gaps in the render, change the measurement constants too**, or
  pages overflow. Yields every 120 sentences. A `verticalScroll` is a safety net for a sentence
  taller than the page.
- Highlight: current sentence gets `secondaryContainer` background; current word bold
  (`highlighted(...)`). Tap a sentence → `seekTo`.
- `ReaderControls`: title, Sleep, Voice, Home; speed chips `SPEEDS = 0.75, 1, 1.25, 1.5, 2`;
  "Page x of y"; book-length `Slider` over sentence indices (scrub previews, commit seeks);
  ◀ Back / Listen-Pause / Next ▶ (page flips seek to page's first sentence).
- `HomeScreen`: Open file / Open folder / Library; Recents; paste box + Paste + Listen;
  `NoEngineNotice` with "Install voice data" (`ACTION_INSTALL_TTS_DATA`) when engine FAILED.
- `LibraryScreen`: count, Add folder, scan message, search field + sort `FilterChip`s (shown when
  > 1 entry; selected chip also gets a ✓ so state is not colour-only), list of `EntryRow`.
- Lazy list keys must be unique: `recent:<uri>`, `<uri>`, voice ids (see D-013).

## Theme.kt

`LectorTheme` — "reading room" identity: warm paper light scheme / dim-study dark scheme
(follows system), serif `bodyLarge` 19 sp / 32 sp line height (dyslexia-friendly leading).
No dynamic color by design.
