# `app/data`

`LibraryStore.kt`, `LibraryView.kt`

## LibraryStore

`LibraryEntry(uri, title, format, addedAt, lastOpened, sentenceIndex)`; `sentenceIndex` filled from resume prefs, not stored in catalog.

- Catalog JSON via `org.json`: `{"entries":[{uri,title,format,addedAt,lastOpened}]}`; atomic write (D-006); unreadable → logged, empty.
- Resume: per-URI prefs; `flush` → `commit()` (on exit).
- `Mutex`; mutations `awaitReady()` until `load()` finishes.
- `addDiscovered` (new URIs only), `markOpened` (sets `lastOpened`), `all()` (title order), `recents(12)`.
- No delete API.

## AppSettings (pure, tested)

`AppSettings(theme, textSize, pauses, privacyMode, lockScreenPlayer, keepScreenOn)`; enums `ThemeMode`, `TextSize` (sp + line height), `PauseLength` (cadence factor 0.5 / 1 / 1.75). `encode()`/`decode(get)` ↔ string map, keys `lector.*`; unknown/corrupt → default per field. `SettingsStore(prefs)` loads/saves. `PrivacyMode.TITLE` (D-025); privacy cover seed is the app name.

## LibraryView (pure, tested)

- `LibrarySort` TITLE / RECENT / ADDED / TYPE; saved by name; unknown → TITLE.
- Search: accent/case-folded; every query word must occur in `title + format`.
- RECENT: opened (newest first), then unopened by title. ADDED: newest first. TYPE: format, then title.
- Sort persisted; query not. UI reads `ReaderUiState.shownLibrary`.
