# Tests

JUnit 4, JVM only. No instrumented tests, no CI. Conventions and manual checklist: [../docs/testing.md](../docs/testing.md).

| Suite | Path | Covers |
|---|---|---|
| `SegmenterTest` | `core/src/test/kotlin/app/lector/core/` | Offsets, abbreviations (incl. Romance, `oldRules`), quotes/dialogue tags, hard split, paragraphs, cadence + `scaled`. JVM breaks less than Android ICU: verify quote cases on device |
| `TextExtractorTest` | same | Extensions, HTML/RTF, sniffing, EPUB order/paths, page `<title>` dropped (D-047), source line breaks / `<pre>` / RTF `\par` / CR LF / wrapped Markdown (D-053) |
| `RomanceTextTest` | same | fr/es/pt/it/ca/ro through txt/md/html; Latin-1, 1252, 1250, declared charset, stray byte; entities; NFC; no-break spaces; RTF hex/`\u`/code page/groups/escapes/footnotes/fields; timed (D-054) |
| `LineUnwrapTest` | same | Wrapped prose joined; verse (short, long capitalised, verse-only doc), one-paragraph-per-line, sentence lists untouched; lists/page numbers/headings/indents kept; hyphens, markers, CJK; timed (D-053) |
| `ResumeRemapTest` | same | Old→new index per sentence (separate and fused titles), unchanged/unrelated texts, 200k sentences timed; `remapByText` for joined lines |
| `ReadingClockTest` | same | Runs only while reading, keeps total across pauses, format/describe growth |
| `SpeechTimelineTest` | same | Time-skip estimates, nearest start, ≥ 1 sentence, clamps, rate; `Timeline` starts/total/`sentenceAt` |
| `TextCleanupTest` | same | #4, #7, #9; linear-time timeouts (D-009) |
| `EmphasisTest` | same | Markers parse/tidy, HTML tags + span styles, Markdown, RTF, plain text unchanged, source markers dropped, `Document.emphasisOf`, linear timeouts (D-048); EPUB per-chapter case in `TextExtractorTest` |
| `AppSettingsTest` | `app/src/test/kotlin/app/lector/data/` | Defaults, save/load round trip, corrupt values, preset rate/pitch |
| `VoicePresetsTest` | same | Encode/decode round trip, broken lines, clamps, replace by name, name cleaning |
| `StyledSentenceTest` | `app/src/test/kotlin/app/lector/ui/` | Bold/italic spans, combined decorations, clipping |
| `LibraryViewTest` | `app/src/test/kotlin/app/lector/data/` | Sorts, search, remove entry / from Recents |
| `CarBrowseTreeTest` | `app/src/test/kotlin/app/lector/media/` | Car tabs, order, ids/subtitles, privacy mode (no titles), unknown ids, `CarCallers` trust rule |
| `ReaderProgressTest` | `app/src/test/kotlin/app/lector/ui/` | `progressPercent` ends/clamps/fallbacks, `sentenceForPercent` (round trip 0–100, nearest, ties), `parseInRange` |

Release workflow checks (D-052): shell, no automated test; run locally against good and bad inputs when changed.

Run: `./gradlew test` (or `:core:test`, `:app:testDebugUnitTest`).

Untested: TTS engine, SAF import, PDF (emphasis checked by hand on device 2026-12-16), `LibraryStore` I/O, Compose UI, media session, lock-screen player, `ReadingSession`, `LectorMediaService` binding (manual: [DHU](../docs/testing.md#android-auto-with-the-desktop-head-unit)).
