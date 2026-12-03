# Invariants & gotchas

Quick checklist of things that silently break if violated. Each points to its rationale.

## Invariants
1. **No permissions, no network** in the manifest or code (D-001). Review every new API for hidden
   permission needs.
2. **`Sentence.start/end` are absolute offsets into `Document.rawText`.** Any segmentation change must
   keep them consistent (tests assert `rawText.substring(start, end)` semantics).
3. **No sentence longer than 3800 chars** reaches TTS (D-010).
4. **`decodeText` and `looksLikeText` agree** (D-008).
5. **Regexes bounded** — no unbounded `.*?` across a document (D-009). Add a timed test with new patterns.
6. **Compose `LazyColumn` keys unique** — voices, recents (`recent:` prefix), library (`uri`) (D-013).
7. **Pagination measurement mirrors rendering** (`PagedReader` paddings/gaps ↔ `paginate` args).
8. **Engine callbacks checked against `generation`**; playback window mutated only on the main looper (D-011).
9. **Library writes go through `LibraryStore.commit`** (atomic) and after `awaitReady()` (D-006).
10. **`applicationId` never changes** (D-012). Persisted pref keys (`lector.*`, `resume:<uri>`) are
    effectively an on-device schema — renaming them loses users' data.

## Gotchas
- Android TTS has **no pause**: pause = stop; resume re-speaks the current sentence from its start.
- `finished` is a `StateFlow<Boolean>` that stays true until the next `speak()` — it is not an event stream.
- If audio focus is denied, `speak()` returns without speaking and without an error state.
- `speak()` is a no-op until `EngineStatus.READY`; the UI disables *Listen* meanwhile.
- `MainActivity` ignores the launch intent on recreation (rotation) by design.
- Folder scans only add **known** extensions (+pdf); arbitrary text files only open directly.
- `fdroid/io.github.quantember.lector.yml` is a stale reference copy (v0.6.0); don't treat it as current.
- `gradle/libs.versions.toml` is a shared catalog: most entries (hilt, room, retrofit, billing, navigation, datastore, turbine, espresso) are unused.
- A comment in `app/build.gradle.kts` mentions `05_release/signing/` — that directory is not in this repo.
- versionCodes 15–20 were skipped; only published codes have changelog files.
- There is no CI configuration in the repo; tests run locally.
- There is no `local.properties` in git — set `sdk.dir` or `ANDROID_HOME` to build.
