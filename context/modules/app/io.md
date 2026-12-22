# `app/io`

`DocumentImporter.kt`, `PdfExtractor.kt`, `TextCache.kt`

## DocumentImporter

SAF only (D-001). Types: `ImportedDoc(title, text, format, emphasis)` (`fromMarked` parses extractor output, D-048), `LibraryItem(name, uri)`, `ImportResult.Ok | Failed(userMessage)`.

`import(uri, onProgress)` (IO; D-036):
0. Text cache hit (key = URI, version `v5|size|lastModified`, `vN` = extractor output version, bump on output changes, D-047; v3 = cached text holds emphasis markers, D-048; v4 = line breaks cleaned, D-053; v5 = encodings/entities/RTF/NFC, D-054; no size → no cache) → done.
1. Display name; advisory SIZE check.
2. `CappedInputStream(MAX_BYTES = 40 MB)` enforces the cap (D-007).
3. pdf → `PdfExtractor` → `LineUnwrap` → `TextExtractor.finish` (pre-unwrap text → `ImportedDoc.oldLineBreaksText`, D-053); known ext → `TextExtractor.extractMarked`; else `looksLikeText` → `decodeText` (sanitized). Result parsed into text + emphasis.
4. Failures: unreadable, lost access, file gone (moved/deleted), too large, scanned PDF (no OCR), blank.
5. Progress: `ImportProgress(message, fraction?)`; PDF per page. Cancel: caller's job inactive → PDF page callback throws `CancellationException` (rethrown past `runCatching`).
6. Extractions ≥ `CACHE_MIN_MS` (500 ms) are cached.

Other: `legacyText(uri, keepPageTitle)` (old-line-break text for resume carry-over; PDF re-extracted, cancellable), `isSupported` (= core + pdf), `rememberFile/rememberFolder` (persist grants), `forget(uri)` (cache entry + that URI's own persisted grant, D-051), `scanFolderRecursive` (BFS, `MAX_DEPTH = 8`, known extensions only, `onFound(count)` after each folder), `nameOf`.

## PdfExtractor

PdfBox-Android, text layer, `sortByPosition`. `EmphasisStripper` overrides `writeString`: bold/italic per glyph font (cached per `PDFont`), marker on each change; mixed word split per glyph only if glyphs spell the text, else majority (D-048). `onPage(page, pages)` via `PDFTextStripper.startPage`. ~50 s for 1000 pages on a phone; spacing/sort settings don't change speed or output for the tab-separated test PDF (probed). R8: `-dontwarn com.gemalto.jp2.JP2Decoder`.

## TextCache

`cacheDir/text/<sha256(uri)>.txt`, first line = version. LRU by file mtime (touched on hit), total ≤ 64 MB; `remove(key)`. Private, no backup; system may clear it.

| Change | Where |
|---|---|
| New text format | `core/TextExtractor` + test |
| New binary format | new extractor here + route in `import` + `isSupported` (D-002) |
| Size cap / scan depth | `MAX_BYTES` / `MAX_DEPTH` |
