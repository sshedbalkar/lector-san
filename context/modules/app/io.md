# `app/io`

`DocumentImporter.kt`, `PdfExtractor.kt`

## DocumentImporter

SAF only (D-001). Types: `ImportedDoc(title, text, format)`, `LibraryItem(name, uri)`, `ImportResult.Ok | Failed(userMessage)`.

`import(uri)` (IO):
1. Display name; advisory SIZE check.
2. `CappedInputStream(MAX_BYTES = 40 MB)` enforces the cap (D-007).
3. pdf → `PdfExtractor`; known ext → `TextExtractor.extract`; else `looksLikeText` → `decodeText`.
4. Failures: unreadable, lost access, file gone (moved/deleted), too large, scanned PDF (no OCR), blank.

Other: `isSupported` (= core + pdf), `rememberFile/rememberFolder` (persist grants), `scanFolderRecursive` (BFS, `MAX_DEPTH = 8`, known extensions only), `nameOf`.

## PdfExtractor

PdfBox-Android, text layer, `sortByPosition`. R8: `-dontwarn com.gemalto.jp2.JP2Decoder`.

| Change | Where |
|---|---|
| New text format | `core/TextExtractor` + test |
| New binary format | new extractor here + route in `import` + `isSupported` (D-002) |
| Size cap / scan depth | `MAX_BYTES` / `MAX_DEPTH` |
