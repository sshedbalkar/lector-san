# `app` UI

`ReaderViewModel.kt`, `ui/ReaderScreen.kt`, `ui/Theme.kt`

## ReaderViewModel

State `ReaderUiState` (one `StateFlow`); derived `engineReady`, `shownLibrary`.

| Method | Effect |
|---|---|
| `setPastedText` | Read text; not a library entry |
| `openUri` | Import, persist grant, `markOpened`, read from resume; error → `importError` |
| `openUris` | 1 → `openUri`; many → add supported to library, show Library |
| `chooseFolder` | Persist grant, scan, add, show Library |
| `showHome` / `showLibrary` | Stop, switch screen |
| `playPause` | Stop + save resume, or speak |
| `seekTo` / `skip` | Clamp, re-speak if playing, save resume |
| `skipSeconds(s)` | `SpeechTimeline.skip` (uses `wordStart` while playing) → `seekTo` |
| `setSpeed` | Persist; re-speak if playing; loaded value clamped 0.5–3 |
| `setSleepTimer` | Delay → stop + save; 0 = off |
| `setLibrarySort` / `setLibraryQuery` | Sort persisted; query not |

Resume: every `RESUME_STEP = 10` sentences while playing; immediate on pause/seek/sleep; flushed in `onCleared`.

## ReaderScreen

- `Scaffold`: top bar on Home/Library; `ReaderControls` bottom bar on Reader. Dialogs: voice, sleep, import error.
- `keepScreenOn` while `isPlaying` (D-005).
- Pickers: `OpenMultipleDocuments(*/*)`, `OpenDocumentTree`.
- `paginate`: greedy pages via `TextMeasurer`; yields every 120 sentences. Measurement constants must match render padding/gaps.
- Highlight: sentence background `secondaryContainer`; word bold. Tap sentence → seek.
- Controls: title, Sleep, Voice, Home; speeds 0.75/1/1.25/1.5/2; page label; sentence slider (preview while dragging, seek on release); time skips `TIME_SKIPS` −1m −10s −5s +5s +10s +1m (spoken descriptions); Back / Listen-Pause / Next.
- Home: open file/folder, Library, Recents, paste box; `NoEngineNotice` when FAILED.
- Library: search + sort chips (> 1 entry; ✓ on selected), entry list.
- List keys unique (D-013).

## Theme

`LectorTheme`: warm paper / dim study schemes by system setting; serif body 19/32 sp. No dynamic color.
