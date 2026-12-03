# `app` UI

`ReaderViewModel.kt`, `ui/ReaderScreen.kt`, `ui/Theme.kt`

## ReaderViewModel

State `ReaderUiState` (one `StateFlow`); holds `pages` (set by the reader) and `timeline` (per document + speed); derived `engineReady`, `pageIndex`, `shownLibrary`. Implements `MediaCommands`; owns `MediaSessionController` ([media.md](media.md)).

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
| `pageBack` / `pageNext` | Previous/next page start (± 1 sentence before pages are measured) |
| `play` / `pause` / `seekToMs` | Media and lock-screen commands |
| `setPages` | Reader reports measured pages |
| `updateSettings(change)` | Persist; pause change → `engine.setCadence` + new `SpeechTimeline` + timeline recomputed |
| `setSpeed` | Persist; re-speak if playing; loaded value clamped 0.5–3 |
| `setSleepTimer` | Delay → stop + save; 0 = off |
| `setLibrarySort` / `setLibraryQuery` | Sort persisted; query not |

Resume: every `RESUME_STEP = 10` sentences while playing; immediate on pause/seek/sleep; flushed in `onCleared`.

## ReaderScreen

- `Scaffold`: top bar on Home/Library; `ReaderControls` bottom bar on Reader. Dialogs: voice, sleep, import error.
- Gear (`SettingsButton`) → `SettingsScreen` (full-screen `Dialog`; voice row opens `VoiceDialog`; About; Credits: original-app and this-version links, D-028/D-029).
- App name always `stringResource(R.string.app_name)` (D-027).
- Reader text size from `settings.textSize`; pagination keyed on the style.
- Pickers: `OpenMultipleDocuments(*/*)`, `OpenDocumentTree`.
- `paginate`: greedy pages via `TextMeasurer`; yields every 120 sentences. Measurement constants must match render padding/gaps.
- Highlight: sentence background `secondaryContainer`; word bold. Tap sentence → seek.
- Controls: title, Sleep, Voice, Home; speeds 0.75/1/1.25/1.5/2; page label; sentence slider (preview while dragging, seek on release); time skips `TIME_SKIPS` −1m −10s −5s +5s +10s +1m (spoken descriptions); Back / Listen-Pause / Next.
- Home: header (open file/folder, Library); `RecentList` fills the remaining height, scrolls inside; paste box anchored at the bottom; < 600 dp tall → whole page scrolls, Recent 200 dp; content `imePadding` keeps it above the keyboard (D-031); `NoEngineNotice` when FAILED.
- Library: search + sort chips (> 1 entry; ✓ on selected), entry list.
- List keys unique (D-013).

## MainActivity

Theme from `settings.theme`. `updateKeepScreenOn`: window `FLAG_KEEP_SCREEN_ON` iff playing ∧ setting ∧ not lock player (D-005, D-025). `updateShowOverLock` also requires `settings.lockScreenPlayer`.

## LockScreenPlayer

See [media.md](media.md).

## Theme

`LectorTheme`: warm paper / dim study schemes by system setting; serif body 19/32 sp. No dynamic color.
