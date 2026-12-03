# `:core` — pure-Kotlin reading model

Path: `core/src/main/kotlin/app/lector/core/` · Build: `core/build.gradle.kts` (Kotlin JVM, Java 17 target)
Tests: `core/src/test/kotlin/app/lector/core/`

**Rule:** no Android imports here, ever (D-003). Anything needing a `Context`, `Uri`, or
Android class belongs in `:app`.

## Files

| File | Symbol(s) | Responsibility |
|---|---|---|
| `Document.kt` | `Sentence`, `Document` | Data model. `Sentence(index, text, start, end, endsParagraph)` — offsets are **absolute** into `Document.rawText`. |
| `TextExtractor.kt` | `object TextExtractor` | Bytes + file name → plain speakable text. Dispatches by extension. Also BOM-aware decoding, binary sniffing, HTML→text, EPUB, RTF, entity decoding. |
| `MarkdownText.kt` | `object MarkdownText` | Markdown → speakable text (strips syntax so TTS doesn't say "asterisk"). Conservative, not a CommonMark parser. |
| `Segmenter.kt` | `class Segmenter(locale, maxSpeakChars=3800)` | Text → `Document`: ICU `BreakIterator` → abbreviation merge → hard split of over-long spans. |
| `ReadingCadence.kt` | `data class ReadingCadence` | Pause after each sentence (180 ms; 550 ms at paragraph end), divided by speech rate clamped to 0.5–4.0. |

## TextExtractor details

- `supportedExtensions`: `txt text md markdown epub htm html xhtml csv tsv log json xml rtf`.
  PDF is **not** here — it's added by the app layer (`DocumentImporter.isSupported`).
- `extract(fileName, bytes)` dispatch:
  `epub → extractEpub` · `htm/html/xhtml → htmlToText(decodeText)` · `rtf → rtfToText` ·
  `md/markdown → MarkdownText.toSpeakable` · everything else → `decodeText` (raw).
- `decodeText`: BOM detection. **Order matters**: UTF-32BE, UTF-32LE (must precede UTF-16LE
  since FF FE 00 00 starts with FF FE), UTF-8 BOM, UTF-16BE, UTF-16LE, else UTF-8. BOM stripped.
  Falls back to UTF-8 if a charset is unavailable.
- `looksLikeText`: accepts any BOM; otherwise rejects any NUL in the first 4 KB and requires
  < 5 % C0 control chars. Must stay in agreement with `decodeText` (D-008).
- EPUB: unzip in memory → `META-INF/container.xml` `full-path` → OPF → manifest `id→href`
  and `<spine>` `itemref` order → each content doc through `htmlToText`, joined with blank lines.
  Hrefs resolved relative to the OPF dir with `..` normalisation; `#fragment` stripped.
- `htmlToText`: drop `<script>/<style>`; drop footnote markers (`NOTEREF_LINK`, `MARKER_LINK`,
  `SUP_WRAPPED_LINK` — issue #4); block tags → newlines; strip tags; `decodeEntities`;
  collapse spaces (incl. NBSP variants); max one blank line.
- `decodeEntities`: **single pass** (so `&amp;#160;` → literal `&#160;`, issue #7); decimal and
  hex numeric refs of any valid code point; a small named table; unknown names left as-is.
- All regexes have **bounded spans** (`{0,1000}` etc.) to stay linear on hostile input (D-009).

## MarkdownText details

Line-oriented: fenced code (``` / ~~~) keeps its text but drops fence lines; drops reference
definitions, horizontal rules, setext underlines, table rules; strips heading `#`, quote `>`,
bullets, task boxes; table rows become comma-separated. Inline: backslash escapes protected via
Private-Use-Area placeholders (U+E000+), images/links keep visible text, footnote refs dropped,
inline code unwrapped, emphasis (`** __ ~~ * _`) unwrapped twice for nesting — emphasis must
**hug a word** so `2 * 3` and `snake_case` survive. Lines > 20 000 chars take a fast path
that just deletes paired markers.

## Segmenter details

- `TITLE_ABBREV` (mr., dr., prof., st., …) always merge with the next span.
- `CONDITIONAL_ABBREV` (etc., e.g., p.m., no., fig., inc., …) merge only if the next span starts
  lowercase or with a digit.
- Merges capped at `MAX_MERGE_CHARS = 400`.
- `splitLong` hard-splits at the last space before `maxSpeakChars` (3800) because Android TTS
  silently drops input > `getMaxSpeechInputLength()` (4000) (D-010).
- `endsParagraph` = last sentence, or ≥ 2 newlines in the gap before the next sentence.

## Tests

| Test class | Covers |
|---|---|
| `SegmenterTest` | offsets, abbreviations, conditional merge, hard split, paragraphs, empty input, cadence scaling |
| `TextExtractorTest` | extension detection, HTML/RTF stripping, `looksLikeText`, EPUB spine order & relative hrefs |
| `TextCleanupTest` | issues #7 (entities), #4 (footnote markers), #9 (Markdown), plus `@Test(timeout = 3000)` linear-time guards |

Run: `./gradlew :core:test` (no Android SDK required for this module's code, though Gradle
still configures `:app`).
