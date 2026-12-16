# `app` UI

`ReaderViewModel.kt`, `playback/ReadingSession.kt`, `ui/ReaderScreen.kt`, `ui/Components.kt`, `ui/Theme.kt`

## ReadingSession (D-042)

Process singleton (`ReadingSession.get`, main thread), `StateFlow<SessionState>`: document, title, uri, `docVersion`, engine status/voices, playing, `interrupted`, `readingClock` (runs iff `engine.speaking`, process lifetime, D-045), position, speed, library/recents, `loading`, `importError` (phone) / `remoteError` (car), sleep, `pages`, `timeline`, settings. Implements `MediaCommands`; owns engine, `LibraryStore`, `DocumentImporter`, `MediaSessionController` ([media.md](media.md)). Never shut down.

| Method | Effect |
|---|---|
| `openText` | Read text; not a library entry |
| `openUri(uri, play, fromCar)` | One load job (replaces any): stop, import, persist grant, `markOpened`, segment, resume; `play` → wait ≤ 15 s for engine READY then speak; failure → `importError` or `remoteError` |
| `cancelLoading` / `close` | Cancel the load / stop + drop the document |
| `removeFromLibrary` / `removeFromRecents` | D-051: close if open, `library.remove` + `importer.forget` / `library.removeFromRecents`; ViewModel returns to Home if the reader showed it |
| `playPause` | Stop + save resume, or speak |
| `pause` | Playing → `playPause`; interrupted → stop (cancels the resume) |
| `resumeAfterInterruption` | Engine's `onInterruptionEnded`: speak from `currentSentence` at current speed (D-043); interruption start saves resume |
| `pasteDraft` / `setPasteDraft` | Home paste box text, memory only, process lifetime (D-043) |
| `seekTo` / `skip` | Clamp, re-speak if playing, save resume |
| `skipSeconds(s)` | `SpeechTimeline.skip` (uses `wordStart` while playing) → `seekTo` |
| `pageBack` / `pageNext` | Previous/next page start (± 1 sentence before pages are measured) |
| `play` | Nothing open → open most recent and read |
| `playFromMediaId` / `playFromSearch` | Car list item / voice search |
| `setPages` | Reader reports measured pages |
| `updateSettings(change)` | Persist; pause change → `engine.setCadence` + new `SpeechTimeline` + timeline recomputed; rate/pitch change → `engine.setTuning`, re-speak if playing |
| `setSpeed` | Persist; re-speak if playing; loaded value clamped 0.5–3 |
| `refreshSpeechRate` | Re-read base rate (Listen, `MainActivity.onResume`); changed → new timeline, re-speak if playing (D-049). Timelines/skips use `heardRate` = speed × base rate |
| `currentVoiceSettings` / `saveVoicePreset` / `deleteVoicePreset` / `applyVoicePreset` | Presets (D-050); apply sets pauses + rate/pitch override via `updateSettings` (re-speak if playing), returns notes (engine differs, voice missing); ViewModel `loadVoicePreset` then `selectVoice` |
| `selectVoice` | Engine voice; restarts current sentence if playing (returns true) |
| `setSleepTimer` | Delay → stop + save; 0 = off |

Resume: every `RESUME_STEP = 10` sentences while playing; immediate on pause/seek/sleep/open/close; flushed by `ReaderViewModel.onCleared` and `LectorMediaService.onDestroy`.

## ReaderViewModel

Screen layer over `ReadingSession`: `ScreenState` (screen, scan banner, voice pill, library sort/query) `combine`d with `SessionState` into `ReaderUiState` (`stateIn`, eager); derived `engineReady`, `pageIndex`, `shownLibrary`. Other methods delegate. A new `docVersion` (phone or car open) → `Screen.READER`; starts on READER if a document is already open. `openUris` (many) / `chooseFolder` scan here; `showHome`/`showLibrary` switch screen, then `close`. `onCleared` only flushes resume: reading continues without the activity.

## ReaderScreen

- Look (D-032): `Backdrop` gradient (document cover colour on Reader, accent on Home/Library) behind a transparent `Scaffold` (needs `contentColor = onBackground`, else text is black). Scaffolds (main, Settings, lock player) pad horizontal `displayCutout` insets: landscape content clears the camera hole. Headers: `ScreenHeader` (Home: `@string/app_title`, up to 2 lines; "Your Library" + Add folder), `ReaderHeader` (↓ Home, "Now reading" + title, `ReadingTimer`, gear). Dialogs: voice, sleep, import error, loading.
- Gear (`SettingsButton`) → `SettingsScreen` (full-screen layer in the activity window, `BackHandler` closes; not a `Dialog`: its window sat below the status bar/after the cutout at full screen size, clipping the bottom and right edge; voice row opens `VoiceDialog`; preset override row (tap → follow Android); Voice presets: `SavePresetDialog` (summary of what is saved, name field, Replace on existing name), `LoadPresetDialog` (tap loads, bin → confirm delete), notes dialog after load (`VoicePresetActions`, D-050); About; Credits: original-app and this-version links, D-028/D-029).
- App name always `stringResource(R.string.app_name)` (D-027).
- Reader text size from `settings.textSize`; pagination keyed on the style.
- Pickers: `OpenMultipleDocuments(*/*)`, `OpenDocumentTree`.
- `paginate` (D-035): heights measured on `Dispatchers.Default`, ≤ 4 workers (`MAX_PAGINATION_WORKERS`), each its own `TextMeasurer` (cache not thread-safe); then greedy packing. Measurement constants must match render padding/gaps.
- Loading feedback (D-036), all after `LOADING_INDICATOR_DELAY_MS` (300 ms): modal `LoadingDialog` for `state.loading` (title, message, `ProgressBar` determinate % or indeterminate, Cancel/back → `cancelLoading`; outside tap ignored); non-modal "Preparing pages… N %" (`paginate` `onProgress`), `InlineLoading` for library-not-loaded (Home recents, Library) and voices while the engine starts; scan banner counts found documents; Play shows a spinner while the engine starts.
- Voice change (D-037): `VoiceNoticePill` drawn after the Settings layer (top, below the status bar): SWITCHING (spinner) → NOW (✓, first word callback after the restart, ≤ 10 s) → gone after 3 s; NEXT when paused. Settings voice summary says "Loading voices…" while the engine starts. `VoiceDialog` opens with the selected voice centred (scroll to it, then back by half the viewport less the row; list clamps at the ends; hidden until placed).
- Emphasis (D-048): `styledSentence(text, document.emphasisOf(i))` (`ui/StyledSentence.kt`: bold weight, italic, underline/line-through combined where they overlap); `paginate` measures the same string; `highlighted` adds the word style on top.
- Highlight (lyrics-style, D-034): current sentence full colour on `primary` 18 % wash; read `onSurface` 40 % (`READ_ALPHA`), upcoming 72 % (`UPCOMING_ALPHA`); word `primary` + 8 % `primary` background, never bold (would shift the line). Only colour may differ between sentences (one measuring style). Tap sentence → seek.
- Controls (D-040): `ThinSlider` over sentences (preview while dragging, seek on release); row: page label · % read (centred, `progressPercent`) · estimated time left. Tap page → `GoToDialog` (1..pages, Go → `seekTo` page start); tap % → `GoToDialog` (0..100, `sentenceForPercent` → `seekTo`). Dialog: prefilled + selected value from when it opened, digits only (≤ `MAX_GO_TO_DIGITS`), `parseInRange` → error + Go disabled when invalid; Cancel/back/outside changes nothing. Then speed pill (menu 0.75/1/1.25/1.5/2) · page Back · round Listen/Pause · page Next · sleep (moon, minutes when set); time skips `TIME_SKIPS` −1m −10s −5s +5s +10s +1m (spoken descriptions). Portrait: the row is pulled `SCRUBBER_ROW_PULL` (14 dp) up into the slider's 48 dp touch area (`pullUp`; labels stay tappable, drags reach the slider), 14 dp above the transport row. Screen height < `COMPACT_CONTROLS_HEIGHT_DP` (480, landscape phones): two rows instead of four (page · scrubber · % · time left; speed · back skips · transport · forward skips · sleep).
- Home: greeting (time of day) + `ReadingTimer` row under the title (D-045); paste box text = local `remember` seeded from `pasteDraft`, written through on every change (D-043; `rememberSaveable` lost it when Home left composition); shortcut tiles (Open file/folder, Library); `RecentList` fills the remaining height, scrolls inside; paste box anchored at the bottom; < 600 dp tall → whole page scrolls, Recent 200 dp; content `imePadding` keeps it above the keyboard (D-031); `NoEngineNotice` when FAILED.
- Library: count, search + sort `SelectPill`s (> 1 entry), entry list. Rows (`EntryRow`): `CoverThumb` + title + "FORMAT · Resume" + bin (`onDelete`): Recents → off Recents at once; Library → `RemoveEntryDialog`, then off the library (D-051).
- List keys unique (D-013).

## MainActivity

`onResume` → `refreshSpeechRate` (D-049). Theme from `settings.theme`; system bar icons follow it (light icons over the lock player). `updateKeepScreenOn`: window `FLAG_KEEP_SCREEN_ON` iff playing ∧ setting ∧ not lock player (D-005, D-025). `updateShowOverLock` also requires `settings.lockScreenPlayer`.

## LockScreenPlayer

See [media.md](media.md).

## Theme

`LectorTheme`: dark-first near-black/grey scheme + light mirror, amber accent (light: deeper amber for contrast); bold sans headings, sans reader text (size from Text size). No dynamic color. `Components.kt`: `Backdrop`, `CoverThumb` (same colours/initials as `CoverArt`), `ScreenHeader`, `PrimaryPill`/`TonalPill`, `SelectPill` (✓ + fill), `ShortcutTile`, `ThinSlider`, `Subtle`, `ReadingTimer` (icon + `ReadingClock.format`, 1 s tick only while running, tabular digits).
