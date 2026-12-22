# `:core`

`core/src/main/kotlin/app/lector/core/` · no Android (D-003) · tests: [../../testing.md](../../testing.md)

| File | Role |
|---|---|
| `Document.kt` | `Sentence(index, text, start, end, endsParagraph)`, `Document(rawText, sentences, emphasis)`. Offsets absolute into `rawText`. `emphasisOf(i)`: spans clipped to sentence i, relative (lazy index). |
| `StyledText.kt` | `Emphasis` (BOLD/ITALIC/UNDERLINE/STRIKETHROUGH), `EmphasisSpan`, `StyledText`; `EmphasisMarks`: markers U+E100–E107 (open/close each), `sanitize`/`strip`/`tidy`/`parse`, linear (D-048). |
| `TextExtractor.kt` | Bytes + name → text; decoding, sniffing, HTML, EPUB, RTF, entities. |
| `MarkdownText.kt` | Markdown → speakable text. |
| `LineUnwrap.kt` | Join hard-wrapped lines, keep verse/lists/headings/dialogue turns (D-053, D-054; hyphen dropped only if the joined word is in the document). `unwrap(text)` (unchanged if not wrapped), `join(lines)` with per-line `width`/`breakBefore`/`breakAfter`. One sort, else linear. |
| `Segmenter.kt` | Text → `Document`. |
| `SpeechTimeline.kt` | Estimated listening time; `skip(...)` → target sentence (D-022); `timeline(doc, rate)` → `Timeline` (start times, total, `sentenceAt(ms)`) for progress bars (D-023). |
| `ResumeRemap.kt` | Carry a saved sentence index from an older extraction to the current one: align from the end, equal or old-ends-with-new (whitespace-insensitive) pairs; dropped → next survivor; < 80 % matched → keep index. Linear (D-047). `remapByText`: same character position (no whitespace/hyphens; scaled if counts differ) for line-break changes (D-053). |
| `ReadingClock.kt` | Session reading time: accumulated ms + `runningSince`; `runningIf(playing, now)`, `elapsedAt(now)`; `format` `00:00` → `1:00:00` → `1d 00:00:00`, `describe` (spoken) (D-045). |
| `ReadingCadence.kt` | Pause after sentence: 180 ms / 550 ms at paragraph end, ÷ rate (clamped 0.5–4). `scaled(factor)` for the pause setting. |

## TextExtractor

- `supportedExtensions`: txt text md markdown epub htm html xhtml csv tsv log json xml rtf. PDF added in `:app`.
- `extractMarked` (emphasis as markers; app caches this) / `extractStyled` (parsed) / `extract` (plain, stripped) — same text (D-048).
- `extract` dispatch: epub → `extractEpub`; htm/html/xhtml → `htmlToText`; rtf → `rtfToText`; md/markdown → `MarkdownText`; txt/text → `decodeText` + `LineUnwrap`; else `decodeText`.
- `oldLineBreaks` / `keepPageTitle`: reproduce pre-D-053 / pre-D-047 output (resume carry-over only). `cleansLineBreaks(name)`: formats D-053 changed (incl. pdf).
- `finish`: last step of every extraction (PDF/unknown in the app too): NFC, soft hyphens dropped (D-054).
- `decodeText(bytes, declared?)`: BOM order UTF-32BE, UTF-32LE, UTF-8, UTF-16BE, UTF-16LE, else UTF-8 if mostly valid, else declared 8-bit charset / `legacyCharset` (1252, Romanian → 1250) (D-054). UTF-32LE before UTF-16LE (shared prefix). Must agree with `looksLikeText` (D-008). Output via `normalizeLineBreaks` (all line ends → `\n`).
- `looksLikeText`: BOM → yes; NUL in first 4 KB → no; < 5 % C0 controls.
- EPUB: in-memory unzip → `container.xml` → OPF → spine order → `htmlToText` per chapter. Hrefs resolved against OPF dir, `..` normalised, `#` stripped.
- `htmlToText` (= strip of `htmlToMarked`): source whitespace runs → one space outside `<pre>` (D-053), drop script/style, page `<title>` (bounded; EPUB chapters repeated it, D-047), footnote markers (#4), `htmlEmphasis` (emphasis tags/`span` styles → markers, one linear scan, tags ≤ 2000 chars), block tags → newlines, strip tags, `decodeEntities`, `tidy`, collapse spaces.
- RTF: `rtfSourceBreaks` (file line ends dropped, D-053), `rtfSkipGroups` (header/destination groups, footnotes), `rtfEmphasis` (control words → markers, group-scoped), `\par`/`\line`/`\sect`/`\page` → `\n`, `rtfChars` (`\'hh` in the code page, `\uN`/`\ucN`, `\~ \- \_`, escaped `\\ \{ \}` via PUA placeholders), then control words/braces stripped (D-054).
- `decodeEntities`: single pass (#7); any valid numeric ref; Latin-1 + HTML 4 punctuation/Latin-Extended names (D-054); unknown kept.
- `normalizeSpaces`: tab, VT, FF, Unicode space separators (not NBSP, narrow NBSP, figure space) → space, 1:1 (offsets kept). Applied to every document before segmenting (`ReadingSession.loadText`): tab-separated PDFs rendered words joined (D-036).
- Regexes bounded (D-009).

## MarkdownText

Fences: keep code, drop fence lines. Drops ref definitions, rules, setext lines, table rules. Strips `#`, `>`, bullets, task boxes; table rows → comma lists. Inline: escapes protected via U+E000 placeholders; links/images → text; footnote refs dropped; code unwrapped; emphasis unwrapped twice (into markers, `toMarked`), only when hugging a word (`2 * 3`, `snake_case` safe). Lines > 20 000 chars: markers deleted without pairing. Lines → `LineUnwrap.join` (raw width; headings/tables/code/hard breaks keep both breaks, list items the one before; `unwrap = false` = old output).

## Segmenter

`BreakIterator` → closers back to their sentence (D-054) → merge abbreviations / dialogue tags → split long. `oldRules = true` = pre-D-054 numbering (resume carry-over).
- `TITLE_ABBREV` (mr., dr., prof., …): always merge.
- `CONDITIONAL_ABBREV` (etc., e.g., p.m., no., …): merge if next starts lowercase/digit.
- Romance (D-054): `ROMANCE_TITLE_ABBREV` always, `ROMANCE_CONDITIONAL_ABBREV` conditional, `ROMAN_NUMBERED` also before Roman numerals; after ?!… a lowercase or dash+lowercase continuation merges (not across `\n`).
- Merge cap 400 chars; hard split at last space ≤ `maxSpeakChars` 3800 (D-010).
- `endsParagraph`: last sentence or ≥ 2 newlines before next.
