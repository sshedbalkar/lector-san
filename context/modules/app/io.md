# `app/io` — importing documents

Files: `app/src/main/kotlin/app/lector/io/DocumentImporter.kt`, `PdfExtractor.kt`
Depends on: `core.TextExtractor`, `androidx.documentfile`, PdfBox-Android

## DocumentImporter

Bridges the **Storage Access Framework** (content:// URIs) to `:core` extraction. SAF is why
Lector needs no storage permission (D-001).

Types: `ImportedDoc(title, text, format)`, `LibraryItem(name, uri)`,
`sealed interface ImportResult { Ok(doc), Failed(message) }` — `Failed.message` is user-facing.

### `import(uri)` (on `Dispatchers.IO`)
1. `displayName` via `OpenableColumns.DISPLAY_NAME` (fallback: URI tail, then "Document").
2. Advisory size check via `OpenableColumns.SIZE` (> 40 MB → Failed).
3. Open stream (`SecurityException` → "Access to this file was lost…").
4. Wrap in **`CappedInputStream(MAX_BYTES = 40 MB)`** — the real enforcement, because many
   providers omit SIZE; throws `FileTooLargeException` (D-007).
5. Route: `pdf` → `PdfExtractor.extract`; `TextExtractor.isSupported` → `TextExtractor.extract`;
   otherwise `looksLikeText` → `decodeText` (BOM-aware) or null.
6. Classify: null → "Couldn't read…"; blank PDF → "no selectable text… OCR isn't supported yet";
   blank → "no readable text"; else `Ok` with title = name without extension.

### Other API
- `isSupported(name)` = `TextExtractor.isSupported || ext == "pdf"` (used by folder scan and multi-select).
- `rememberFile(uri)` / `rememberFolder(treeUri)` → `takePersistableUriPermission(READ)` so
  Recents/Library survive reboot.
- `scanFolderRecursive(treeUri)` → BFS with `DocumentFile`, `MAX_DEPTH = 8`, collects supported
  files sorted by name. Unknown-extension text files are **not** picked up by scans (only by direct open).
- `nameOf(uri)` — public display-name helper used by multi-select.

## PdfExtractor

`PDFBoxResourceLoader.init(context)` once (lazy in `DocumentImporter`), then
`PDDocument.load(input)` + `PDFTextStripper(sortByPosition = true)`. Text layer only; scanned
PDFs yield nothing (no OCR). R8 rule `-dontwarn com.gemalto.jp2.JP2Decoder` in
`app/proguard-rules.pro` covers PdfBox's optional JPEG-2000 decoder.

## Where to change things

| Want to… | Touch |
|---|---|
| Support a new text format | `core/TextExtractor` (`supportedExtensions` + `extract` branch) + tests |
| Support a new binary format needing a library | new extractor in `app/io`, route in `import`, `isSupported`; library must be FOSS/F-Droid-clean (D-002) |
| Change size limit | `DocumentImporter.MAX_BYTES` (both messages derive from it) |
| Change scan depth | `DocumentImporter.MAX_DEPTH` |
