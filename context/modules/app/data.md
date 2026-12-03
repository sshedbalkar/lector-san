# `app/data` — library & resume

Files: `app/src/main/kotlin/app/lector/data/LibraryStore.kt`, `LibraryView.kt`
Test: `app/src/test/kotlin/app/lector/data/LibraryViewTest.kt`

## LibraryStore (Android; `Context`)

`LibraryEntry(uri, title, format, addedAt, lastOpened = 0, sentenceIndex = 0)` — `sentenceIndex`
is **not stored in the catalog**; it is filled from the resume prefs on read.

- Catalog: `filesDir/library.json` → `{"entries":[{uri,title,format,addedAt,lastOpened}]}` via
  platform `org.json` (no serialization library — D-002).
- Resume: SharedPreferences `lector_prefs`, key `"resume:" + uri`. Cheap per-key writes during
  playback; `flush = true` uses `commit()` (used in `onCleared`).
- Concurrency: `Mutex` + `CompletableDeferred ready`. `load()` completes `ready`; `addDiscovered`
  and `markOpened` `awaitReady()` first so an early open can't be clobbered by a late load.
- **Atomic write**: `commit()` writes `library.json.tmp` then `renameTo` (D-006). Failure is
  logged and leaves the old catalog. An unreadable catalog on load is logged (`LectorLibrary` tag)
  and treated as empty.
- `addDiscovered(items: List<Triple<uri,title,format>>, now)` — inserts new URIs only.
- `markOpened(uri, title, format, now)` — sets `lastOpened` (inserts if new). Drives Recents.
- `all()` — title-sorted, with resume annotated. `recents(limit = 12)` — opened entries by `lastOpened` desc.
- There is **no remove/delete** API yet.

## LibraryView (pure Kotlin; unit-tested)

- `enum LibrarySort(label) { TITLE, RECENT ("Last opened"), ADDED, TYPE }`; `fromSaved(name)`
  falls back to `TITLE`. Persisted by `name` in `lector_prefs` / `lector.librarySort`.
- `arrange(entries, sort, query)`:
  - Search: fold (NFD, strip marks, lowercase, collapse whitespace) query and `title + " " + format`;
    every query word must be a substring, any order.
  - Sorts: TITLE (folded title) · RECENT (opened first by lastOpened desc, then never-opened by title)
    · ADDED (addedAt desc, then title) · TYPE (format, then title).
- The search query is **not** persisted (quick filter); sort **is**.
- Exposed to UI via computed property `ReaderUiState.shownLibrary`.
