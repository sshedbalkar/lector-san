package app.lector.io

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Extracted text of slow-to-open documents (a 1000-page PDF takes about a minute), kept in
 * the app's private cache so reopening is instant (D-036). Never leaves the device: the
 * cache directory is private, excluded from backup, and the system may clear it at any time.
 *
 * One file per document, named by a hash of its URI. Its first line is a version string
 * built from the file's size and modification time; any change to the file misses.
 * Least recently used entries go once the cache exceeds [MAX_TOTAL_BYTES].
 */
class TextCache(context: Context) {

    private val dir = File(context.cacheDir, "text")

    fun get(key: String, version: String): String? = runCatching {
        val file = fileFor(key)
        if (!file.isFile) return null
        val content = file.readText()
        val newline = content.indexOf('\n')
        if (newline < 0 || content.substring(0, newline) != version) return null
        file.setLastModified(System.currentTimeMillis()) // recently used
        content.substring(newline + 1)
    }.getOrNull()

    fun put(key: String, version: String, text: String) {
        runCatching {
            dir.mkdirs()
            val file = fileFor(key)
            val tmp = File(dir, file.name + ".tmp")
            tmp.writeText(version + "\n" + text)
            if (!tmp.renameTo(file)) tmp.delete()
            prune()
        }
    }

    /** Drop [key]'s cached text (the document was removed from the library). */
    fun remove(key: String) {
        runCatching { fileFor(key).delete() }
    }

    private fun prune() {
        val files = dir.listFiles { f -> f.isFile && !f.name.endsWith(".tmp") }?.toMutableList() ?: return
        var total = files.sumOf { it.length() }
        files.sortBy { it.lastModified() } // oldest use first
        for (f in files) {
            if (total <= MAX_TOTAL_BYTES) break
            total -= f.length()
            f.delete()
        }
    }

    private fun fileFor(key: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.txt")
    }

    private companion object {
        const val MAX_TOTAL_BYTES = 64L * 1024 * 1024
    }
}
