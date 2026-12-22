package app.lector.io

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import app.lector.core.EmphasisMarks
import app.lector.core.EmphasisSpan
import app.lector.core.LineUnwrap
import app.lector.core.TextExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/**
 * A document loaded from a file (extension already stripped from [title]; [format] kept).
 * [emphasis]: its bold/italic/underline/strikethrough, offsets into [text].
 */
data class ImportedDoc(
    val title: String,
    val text: String,
    val format: String,
    val emphasis: List<EmphasisSpan> = emptyList(),
    /** A fresh PDF's text before its lines were joined (D-053), to carry an old position over. */
    val oldLineBreaksText: String? = null,
) {
    companion object {
        /** From extractor output with [EmphasisMarks] in it. */
        fun fromMarked(title: String, marked: String, format: String, oldLineBreaksText: String? = null): ImportedDoc {
            val styled = EmphasisMarks.parse(marked)
            return ImportedDoc(title, styled.text, format, styled.emphasis, oldLineBreaksText)
        }
    }
}

/** One openable entry discovered in a folder scan. */
data class LibraryItem(val name: String, val uri: Uri)

/** What an import is doing, for the loading dialog: [fraction] is null when unknown. */
data class ImportProgress(val message: String, val fraction: Float? = null)

/** Result of importing a document, with a user-facing message on failure. */
sealed interface ImportResult {
    data class Ok(val doc: ImportedDoc) : ImportResult
    data class Failed(val message: String) : ImportResult
}

/**
 * Bridges Android's Storage Access Framework to text extraction. Uses SAF
 * (content:// URIs) throughout, so Lector needs NO storage permission — the user
 * grants access per-file or per-folder through the system picker. A persisted
 * folder (tree) grant also covers the files inside it, so we store many file URIs
 * against a handful of folder grants; directly-opened single files get their own
 * persisted grant so they survive a reboot.
 */
class DocumentImporter(context: Context) {

    private val appContext = context.applicationContext
    private val pdf by lazy { PdfExtractor(appContext) }
    private val cache = TextCache(appContext)

    fun isSupported(name: String): Boolean =
        TextExtractor.isSupported(name) || extensionOf(name) == "pdf"

    /**
     * Read + extract a single document, classifying failures for the UI. [onProgress] reports
     * what is happening (PDFs: page by page). Slow extractions are cached (D-036), so the
     * next open of an unchanged file is instant. Cancelling the calling coroutine stops a PDF
     * at the next page.
     */
    suspend fun import(uri: Uri, onProgress: (ImportProgress) -> Unit = {}): ImportResult = withContext(Dispatchers.IO) {
        val job = currentCoroutineContext()[Job]
        val name = displayName(uri) ?: "Document"
        val ext = extensionOf(name)

        val size = fileSize(uri)
        val cacheKey = uri.toString()
        // Size + modification time identify this version of the file; without a size the
        // cache could not notice an edit, so it is not used.
        // The leading "vN" is the extractor's output version: bump it whenever extraction
        // changes what text a file yields, so cached books are extracted again (v2: page
        // <title> no longer read, D-047; v3: emphasis kept as EmphasisMarks in the cached text;
        // v4: line breaks cleaned up, D-053; v5: RTF escapes, 8-bit encodings, entities, NFC, D-054).
        val version = size?.let { "v5|$it|${lastModified(uri) ?: "-"}" }
        version?.let { v -> cache.get(cacheKey, v) }?.let { cached ->
            return@withContext ImportResult.Ok(ImportedDoc.fromMarked(name.substringBeforeLast('.'), cached, ext))
        }

        if (size != null && size > MAX_BYTES) {
            return@withContext ImportResult.Failed(
                "This file is too large to read on-device (${size / (1024 * 1024)} MB, limit ${MAX_BYTES / (1024 * 1024)} MB).",
            )
        }

        val stream = try {
            appContext.contentResolver.openInputStream(uri)
        } catch (e: SecurityException) {
            return@withContext ImportResult.Failed(
                "Access to this file was lost. Reopen it from its folder or reselect it.",
            )
        } catch (e: java.io.FileNotFoundException) {
            // Moved or deleted since it was last opened (Recents, Library). Uncaught, this
            // crashed the app when a stale entry was tapped.
            return@withContext ImportResult.Failed(
                "This file is no longer available. It may have been moved, renamed or deleted.",
            )
        } ?: return@withContext ImportResult.Failed("Couldn’t open that file.")

        // The up-front size check above is advisory: fileSize() returns null whenever the
        // SAF provider omits OpenableColumns.SIZE (common for cloud and virtual files),
        // and the cap was then skipped entirely while readBytes() pulled the whole file
        // into memory. Enforcing the limit on the STREAM covers every extraction path —
        // PDF included — whether or not the provider told us the size.
        val started = System.nanoTime()
        onProgress(ImportProgress(if (ext == "pdf") "Opening the PDF…" else "Reading the file…"))
        var pdfLines: String? = null // the PDF's own lines, before LineUnwrap
        val outcome = stream.use { s ->
            runCatching {
                val capped = CappedInputStream(s, MAX_BYTES)
                when {
                    ext == "pdf" -> pdf.extract(capped) { page, pages ->
                        if (job?.isActive == false) throw CancellationException("import cancelled")
                        onProgress(ImportProgress("Reading page $page of $pages…", page / pages.toFloat()))
                    }.let { lines ->
                        pdfLines = lines
                        // Every visual line of a PDF ends in a line break: join the wrapped ones.
                        TextExtractor.finish(EmphasisMarks.tidy(LineUnwrap.unwrap(lines)))
                    }
                    TextExtractor.isSupported(name) -> TextExtractor.extractMarked(name, capped.readBytes())
                    else -> {
                        val bytes = capped.readBytes()
                        // Decode by BOM, not by assumption: looksLikeText() accepts
                        // UTF-16/32 on their BOM, so decoding as UTF-8 here produced
                        // mojibake for exactly the files the sniffer just admitted.
                        if (TextExtractor.looksLikeText(bytes)) TextExtractor.finish(EmphasisMarks.sanitize(TextExtractor.decodeText(bytes))) else null
                    }
                }
            }
        }
        outcome.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        if (outcome.exceptionOrNull() is FileTooLargeException) {
            return@withContext ImportResult.Failed(
                "This file is too large to read on-device (limit ${MAX_BYTES / (1024 * 1024)} MB).",
            )
        }
        val text = outcome.getOrNull() // with EmphasisMarks

        when {
            text == null -> ImportResult.Failed(
                "Couldn’t read that file. Try TXT, Markdown, EPUB, PDF, or another text file.",
            )
            EmphasisMarks.strip(text).isBlank() && ext == "pdf" -> ImportResult.Failed(
                "This PDF has no selectable text — it looks like a scanned image. Text recognition (OCR) isn’t supported yet.",
            )
            EmphasisMarks.strip(text).isBlank() -> ImportResult.Failed("That file has no readable text.")
            else -> {
                val trimmed = text.trim()
                val tookMs = (System.nanoTime() - started) / 1_000_000
                if (version != null && tookMs >= CACHE_MIN_MS) cache.put(cacheKey, version, trimmed)
                ImportResult.Ok(
                    ImportedDoc.fromMarked(name.substringBeforeLast('.'), trimmed, ext, pdfLines?.let { TextExtractor.finish(EmphasisMarks.strip(it)) }),
                )
            }
        }
    }

    private fun lastModified(uri: Uri): Long? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    if (idx >= 0 && !c.isNull(idx)) return@runCatching c.getLong(idx)
                }
                null
            }
    }.getOrNull()

    /** Persist read access to a chosen folder so it (and its files) survive restarts. */
    fun rememberFolder(treeUri: Uri) = persistRead(treeUri)

    /** Persist read access to a directly-opened file so Recents can reopen it later. */
    fun rememberFile(uri: Uri) = persistRead(uri)

    /**
     * A document left the library: drop its cached text and the read access granted when it
     * was opened directly (Android caps persisted grants per app). Grants for whole folders
     * are kept; they cover other books.
     */
    fun forget(uri: Uri) {
        cache.remove(uri.toString())
        runCatching {
            val held = appContext.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
            if (held) appContext.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun persistRead(uri: Uri) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    /**
     * Recursively collect supported documents under [treeUri]. Depth-bounded to
     * avoid pathological trees; SAF traversal is slow, so this runs on IO.
     */
    suspend fun scanFolderRecursive(treeUri: Uri, onFound: (Int) -> Unit = {}): List<LibraryItem> = withContext(Dispatchers.IO) {
        val root = runCatching { DocumentFile.fromTreeUri(appContext, treeUri) }.getOrNull()
            ?: return@withContext emptyList()
        val found = mutableListOf<LibraryItem>()
        val queue = ArrayDeque<Pair<DocumentFile, Int>>()
        queue.add(root to 0)
        while (queue.isNotEmpty()) {
            val (dir, depth) = queue.removeFirst()
            for (child in runCatching { dir.listFiles() }.getOrNull() ?: emptyArray()) {
                when {
                    child.isDirectory && depth < MAX_DEPTH -> queue.add(child to depth + 1)
                    child.isFile && child.name?.let(::isSupported) == true ->
                        child.name?.let { found.add(LibraryItem(it, child.uri)) }
                }
            }
            onFound(found.size) // after each folder: the banner counts up
        }
        found.sortedBy { it.name.lowercase() }
    }

    private fun fileSize(uri: Uri): Long? {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !c.isNull(idx)) return c.getLong(idx)
                }
            }
        return null
    }

    /** File name to show in the library (picker display name; falls back to the URI tail). */
    fun nameOf(uri: Uri): String =
        displayName(uri) ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Document"

    /**
     * The text this app extracted from [uri] before line breaks were cleaned up (D-053) and,
     * with [keepPageTitle], also before page `<title>`s were dropped (D-047), for carrying an
     * old resume position over. Null when the file can't be read. A PDF is extracted again
     * (slow; a fresh import hands its own over in [ImportedDoc.oldLineBreaksText]).
     */
    suspend fun legacyText(uri: Uri, keepPageTitle: Boolean): String? = withContext(Dispatchers.IO) {
        val job = currentCoroutineContext()[Job]
        val name = displayName(uri) ?: return@withContext null
        runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { s ->
                val capped = CappedInputStream(s, MAX_BYTES)
                if (extensionOf(name) == "pdf") {
                    TextExtractor.finish(
                        EmphasisMarks.strip(
                            pdf.extract(capped) { _, _ -> if (job?.isActive == false) throw CancellationException("cancelled") },
                        ),
                    )
                } else {
                    TextExtractor.extract(name, capped.readBytes(), keepPageTitle = keepPageTitle, oldLineBreaks = true)
                }
            }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()
    }

    private fun displayName(uri: Uri): String? {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

    private companion object {
        const val MAX_DEPTH = 8
        /** Extractions at least this slow are cached; quick ones are not worth the space. */
        const val CACHE_MIN_MS = 500L
        const val MAX_BYTES = 40L * 1024 * 1024 // 40 MB
    }
}

/** Thrown by [CappedInputStream] once a stream exceeds its byte limit. */
private class FileTooLargeException : java.io.IOException("stream exceeded size cap")

/**
 * Fails fast once more than [limit] bytes have been read.
 *
 * This is the enforcement the up-front `OpenableColumns.SIZE` check cannot provide:
 * a provider that does not report a size left the cap unchecked, so a multi-gigabyte
 * file was read wholly into memory and the app died with an OOM rather than a message.
 * Bounding the stream makes the limit true for every caller, including the PDF path
 * that never went through readBytes() at all.
 */
private class CappedInputStream(inner: java.io.InputStream, private val limit: Long) :
    java.io.FilterInputStream(inner) {

    private var seen = 0L

    private fun count(n: Int): Int {
        if (n > 0) {
            seen += n
            if (seen > limit) throw FileTooLargeException()
        }
        return n
    }

    override fun read(): Int {
        val b = super.read()
        if (b >= 0) count(1)
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int = count(super.read(b, off, len))
}
