# `:core`

`core/src/main/kotlin/app/lector/core/` · no Android (D-003) · tests: [../../testing.md](../../testing.md)

| File | Role |
|---|---|
| `Document.kt` | `Sentence(index, text, start, end, endsParagraph)`, `Document(rawText, sentences, emphasis)`. Offsets absolute into `rawText`. `emphasisOf(i)`: spans clipped to sentence i, relative (lazy index). |
| `StyledText.kt` | `Emphasis` (BOLD/ITALIC/UNDERLINE/STRIKETHROUGH), `EmphasisSpan`, `StyledText`; `EmphasisMarks`: markers U+E100–E107 (open/close each), `sanitize`/`strip`/`tidy`/`parse`, linear (D-048). |
| `TextExtractor.kt` | Bytes + name → text; decoding, sniffing, HTML, EPUB, RTF, entities. |
| `MarkdownText.kt` | Markdown → speakable text. |
| `Segmenter.kt` | Text → `Document`. |
| `SpeechTimeline.kt` | Estimated listening time; `skip(...)` → target sentence (D-022); `timeline(doc, rate)` → `Timeline` (start times, total, `sentenceAt(ms)`) for progress bars (D-023). |
| `ResumeRemap.kt` | Carry a saved sentence index from an older extraction to the current one: align from the end, equal or old-ends-with-new (whitespace-insensitive) pairs; dropped → next survivor; < 80 % matched → keep index. Linear (D-047). |
| `ReadingClock.kt` | Session reading time: accumulated ms + `runningSince`; `runningIf(playing, now)`, `elapsedAt(now)`; `format` `00:00` → `1:00:00` → `1d 00:00:00`, `describe` (spoken) (D-045). |
| `ReadingCadence.kt` | Pause after sentence: 180 ms / 550 ms at paragraph end, ÷ rate (clamped 0.5–4). `scaled(factor)` for the pause setting. |

## TextExtractor

- `supportedExtensions`: txt text md markdown epub htm html xhtml csv tsv log json xml rtf. PDF added in `:app`.
- `extractMarked` (emphasis as markers; app caches this) / `extractStyled` (parsed) / `extract` (plain, stripped) — same text (D-048).
- `extract` dispatch: epub → `extractEpub`; htm/html/xhtml → `htmlToText`; rtf → `rtfToText`; md/markdown → `MarkdownText`; else `decodeText`.
- `decodeText`: BOM order UTF-32BE, UTF-32LE, UTF-8, UTF-16BE, UTF-16LE, else UTF-8. UTF-32LE before UTF-16LE (shared prefix). Must agree with `looksLikeText` (D-008).
- `looksLikeText`: BOM → yes; NUL in first 4 KB → no; < 5 % C0 controls.
- EPUB: in-memory unzip → `container.xml` → OPF → spine order → `htmlToText` per chapter. Hrefs resolved against OPF dir, `..` normalised, `#` stripped.
- `htmlToText` (= strip of `htmlToMarked`): drop script/style, page `<title>` (bounded; EPUB chapters repeated it, D-047), footnote markers (#4), `htmlEmphasis` (emphasis tags/`span` styles → markers, one linear scan, tags ≤ 2000 chars), block tags → newlines, strip tags, `decodeEntities`, `tidy`, collapse spaces.
- RTF: `rtfEmphasis` (control words → markers, group-scoped) then the crude regex strip.
- `decodeEntities`: single pass (#7); any valid numeric ref; small named table; unknown kept.
- `normalizeSpaces`: tab, VT, FF, Unicode space separators (not NBSP) → space, 1:1 (offsets kept). Applied to every document before segmenting (`ReadingSession.loadText`): tab-separated PDFs rendered words joined (D-036).
- Regexes bounded (D-009).

## MarkdownText

Fences: keep code, drop fence lines. Drops ref definitions, rules, setext lines, table rules. Strips `#`, `>`, bullets, task boxes; table rows → comma lists. Inline: escapes protected via U+E000 placeholders; links/images → text; footnote refs dropped; code unwrapped; emphasis unwrapped twice (into markers, `toMarked`), only when hugging a word (`2 * 3`, `snake_case` safe). Lines > 20 000 chars: markers deleted without pairing.

## Segmenter

`BreakIterator` → merge abbreviations → split long.
- `TITLE_ABBREV` (mr., dr., prof., …): always merge.
- `CONDITIONAL_ABBREV` (etc., e.g., p.m., no., …): merge if next starts lowercase/digit.
- Merge cap 400 chars; hard split at last space ≤ `maxSpeakChars` 3800 (D-010).
- `endsParagraph`: last sentence or ≥ 2 newlines before next.
