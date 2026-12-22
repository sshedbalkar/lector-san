package app.lector.core

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.text.Normalizer
import java.util.zip.ZipInputStream

/**
 * Extracts plain, speakable text from a supported document, dispatching by file
 * name. Pure JVM (no Android): resolving a content:// URI to bytes is the app
 * layer's job — this operates on the bytes, so it stays unit-testable.
 *
 * Supported v0.2: .txt/.md/.text and .epub. PDF is deferred (needs a text-
 * extraction library — PdfRenderer only rasterizes). MOBI/AZW are proprietary
 * and out of scope.
 */
object TextExtractor {

    /** Formats this pure-JVM extractor handles directly. PDF is added by the app layer. */
    val supportedExtensions = setOf(
        "txt", "text", "md", "markdown", "epub",
        "htm", "html", "xhtml", "csv", "tsv", "log", "json", "xml", "rtf",
    )

    fun isSupported(fileName: String): Boolean =
        extensionOf(fileName) in supportedExtensions

    /** Formats whose text changed when page `<title>`s stopped being read (D-047). */
    fun readsHtml(fileName: String): Boolean = extensionOf(fileName) in setOf("epub", "htm", "html", "xhtml")

    /**
     * Formats whose line breaks changed after 1.1.1 (D-053): wrapped lines joined (txt, Markdown;
     * PDF in the app), source line breaks ignored (HTML, EPUB, RTF).
     */
    fun cleansLineBreaks(fileName: String): Boolean = extensionOf(fileName) in LINE_CLEANUP

    private val LINE_CLEANUP = setOf("txt", "text", "md", "markdown", "epub", "htm", "html", "xhtml", "rtf", "pdf")

    /**
     * Speakable text of [bytes]. [keepPageTitle] reproduces the output from before page
     * `<title>`s were dropped (D-047), [oldLineBreaks] from before line breaks were cleaned up
     * (D-053); both only carry old resume positions over ([ResumeRemap]).
     */
    fun extract(
        fileName: String,
        bytes: ByteArray,
        keepPageTitle: Boolean = false,
        oldLineBreaks: Boolean = false,
    ): String = EmphasisMarks.strip(extractMarked(fileName, bytes, keepPageTitle, oldLineBreaks))

    /** Like [extract], keeping bold/italic/underline/strikethrough for display. */
    fun extractStyled(fileName: String, bytes: ByteArray): StyledText =
        EmphasisMarks.parse(extractMarked(fileName, bytes))

    /**
     * Speakable text with emphasis as [EmphasisMarks] (what the app caches). Plain-text formats
     * carry none; any marker characters already in the file are dropped.
     */
    fun extractMarked(
        fileName: String,
        bytes: ByteArray,
        keepPageTitle: Boolean = false,
        oldLineBreaks: Boolean = false,
    ): String = finish(
        when (extensionOf(fileName)) {
            "epub" -> extractEpub(bytes, keepPageTitle, oldLineBreaks)
            "htm", "html", "xhtml" -> htmlToMarked(decodeText(bytes, declaredCharset(bytes)), keepPageTitle, oldLineBreaks)
            "rtf" -> rtfToMarked(EmphasisMarks.sanitize(decodeText(bytes)), oldLineBreaks)
            "md", "markdown" -> MarkdownText.toMarked(decodeText(bytes), unwrap = !oldLineBreaks)
            "txt", "text" -> EmphasisMarks.sanitize(decodeText(bytes)).let { if (oldLineBreaks) it else LineUnwrap.unwrap(it) }
            else -> EmphasisMarks.sanitize(decodeText(bytes)) // csv/tsv/log/json/xml: lines are structure
        },
    )

    /**
     * Last step for every format (PDF too, in the app): composed accents (NFC: "e" + combining
     * acute → "é"; macOS files and some PDFs decompose them, which TTS engines and word
     * matching handle badly) and no soft hyphens (invisible; some engines pause on them).
     * Neither changes sentences.
     */
    fun finish(marked: String): String {
        var s = marked
        if (!Normalizer.isNormalized(s, Normalizer.Form.NFC)) s = Normalizer.normalize(s, Normalizer.Form.NFC)
        if (s.indexOf(SOFT_HYPHEN) >= 0) s = s.replace(SOFT_HYPHEN.toString(), "")
        return s.trim()
    }

    private const val SOFT_HYPHEN = '\u00AD'

    /**
     * Horizontal whitespace other than a plain space (tab, vertical tab, form feed, the
     * Unicode space separators such as en/em/thin spaces and the ideographic space) becomes
     * a plain space, one character for one so offsets are kept. Some PDFs (e.g. calibre
     * output) separate every word with a tab, which a text view renders as a jump to the
     * next tab stop, often almost nothing ("Tworoads"). No-break spaces ([NO_BREAK_SPACES])
     * stay: they already render as a space and keep their meaning. Linear time, no regex.
     */
    fun normalizeSpaces(text: String): String {
        if (text.none(::isOddSpace)) return text
        val out = CharArray(text.length)
        for (i in text.indices) out[i] = if (isOddSpace(text[i])) ' ' else text[i]
        return String(out)
    }

    private fun isOddSpace(c: Char): Boolean =
        c == '\t' || c == '\u000B' || c == '\u000C' ||
            (c != ' ' && c !in NO_BREAK_SPACES && Character.getType(c) == Character.SPACE_SEPARATOR.toInt())

    /** No-break, narrow no-break (French "Quoi ?") and figure spaces: they keep their meaning. */
    private const val NO_BREAK_SPACES = "\u00A0\u202F\u2007"

    /**
     * Decode using the byte-order mark when one is present, else UTF-8; bytes that aren't
     * valid UTF-8 are an older 8-bit encoding (see [legacyCharset]; [declared], e.g. an HTML
     * `<meta charset>`, wins when it names one this device has).
     *
     * [looksLikeText] admits UTF-16/UTF-32 on the strength of their BOM — but every
     * decode site used to assume UTF-8 unconditionally, so those files were accepted
     * and then turned into mojibake full of NULs. The sniffer was widened without
     * widening the decoder, which converted a clean rejection into silent corruption.
     * The two must agree; this is the half that was missing.
     *
     * Order matters: the UTF-32LE BOM (FF FE 00 00) begins with the UTF-16LE BOM
     * (FF FE), so UTF-32LE must be tested first or every UTF-32LE file decodes as
     * UTF-16LE. The BOM itself is stripped — it is metadata, not content.
     */
    fun decodeText(bytes: ByteArray, declared: String? = null): String {
        fun at(i: Int) = if (i < bytes.size) bytes[i].toInt() and 0xFF else -1
        // UTF-32 is not guaranteed on every Android charset provider; fall back rather
        // than throw, since a garbled book still beats an unreadable one.
        fun decode(offset: Int, charsetName: String): String =
            runCatching { String(bytes, offset, bytes.size - offset, charset(charsetName)) }
                .getOrElse { bytes.toString(Charsets.UTF_8) }

        return normalizeLineBreaks(
            when {
                at(0) == 0x00 && at(1) == 0x00 && at(2) == 0xFE && at(3) == 0xFF -> decode(4, "UTF-32BE")
                at(0) == 0xFF && at(1) == 0xFE && at(2) == 0x00 && at(3) == 0x00 -> decode(4, "UTF-32LE")
                at(0) == 0xEF && at(1) == 0xBB && at(2) == 0xBF -> decode(3, "UTF-8")
                at(0) == 0xFE && at(1) == 0xFF -> decode(2, "UTF-16BE")
                at(0) == 0xFF && at(1) == 0xFE -> decode(2, "UTF-16LE")
                isUtf8(bytes) -> bytes.toString(Charsets.UTF_8)
                else -> decode(0, declared?.takeIf(::isEightBit) ?: legacyCharset(bytes))
            },
        )
    }

    /**
     * UTF-8 unless invalid sequences outnumber a tenth of the valid multi-byte ones: a UTF-8
     * book with a few stray bytes (or cut mid-character) stays UTF-8; Latin-1 text, where an
     * accented letter is followed by plain ASCII, has almost no valid sequences. Linear.
     */
    private fun isUtf8(bytes: ByteArray): Boolean {
        var valid = 0
        var invalid = 0
        var i = 0
        while (i < bytes.size) {
            val b = bytes[i].toInt() and 0xFF
            val need = when {
                b < 0x80 -> 0
                b in 0xC2..0xDF -> 1
                b in 0xE0..0xEF -> 2
                b in 0xF0..0xF4 -> 3
                else -> -1
            }
            if (need == 0) { i++; continue }
            var ok = need > 0 && i + need < bytes.size
            if (ok) for (k in 1..need) if ((bytes[i + k].toInt() and 0xC0) != 0x80) { ok = false; break }
            if (ok) { valid++; i += need + 1 } else { invalid++; i++ }
        }
        return invalid * 10 <= valid
    }

    /** A declared charset we can trust for non-UTF-8 bytes: a known single-byte one. */
    private fun isEightBit(name: String): Boolean =
        runCatching { charset(name).newEncoder().maxBytesPerChar() == 1f }.getOrDefault(false)

    /**
     * Older 8-bit text (French, Spanish, Portuguese, Italian, Catalan… saved as Latin-1 or
     * Windows-1252, which decoded as UTF-8 gave "caf�"): Windows-1252, a superset of Latin-1's
     * letters. Romanian ş ţ (Windows-1250 / ISO-8859-2; ă â î are the same bytes) would read as
     * º þ, so letters around those bytes switch to Windows-1250. Linear.
     */
    fun legacyCharset(bytes: ByteArray): String {
        fun letter(i: Int): Boolean {
            if (i !in bytes.indices) return false
            val v = bytes[i].toInt() and 0xFF
            return v in 0x41..0x5A || v in 0x61..0x7A || v >= 0xC0
        }
        var romanian = 0
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            // ş/ţ start or sit inside words; º ª (after a number) and þ rarely precede a letter.
            if ((v == 0xBA || v == 0xAA || v == 0xFE || v == 0xDE) && letter(i + 1) && (i == 0 || letter(i - 1) || bytes[i - 1].toInt() == 0x20)) romanian++
        }
        val name = if (romanian >= 3) "windows-1250" else "windows-1252"
        return if (runCatching { charset(name) }.isSuccess) name else "ISO-8859-1"
    }

    /** The `charset` an HTML/XHTML file declares in its first 2 KB (meta tag or XML prolog). */
    private fun declaredCharset(bytes: ByteArray): String? {
        val head = String(bytes, 0, minOf(bytes.size, 2048), Charsets.ISO_8859_1)
        return (CHARSET_META.find(head) ?: XML_ENCODING.find(head))?.groupValues?.get(1)
    }

    private val CHARSET_META = Regex("""charset\s{0,5}=\s{0,5}["']?([A-Za-z0-9_.:-]{1,40})""", RegexOption.IGNORE_CASE)
    private val XML_ENCODING = Regex("""<\?xml[^>]{0,200}encoding\s{0,5}=\s{0,5}["']([A-Za-z0-9_.:-]{1,40})""", RegexOption.IGNORE_CASE)

    /**
     * Every line ending as `\n`: CR LF (Windows), lone CR (old Mac), NEL and the line separator
     * become `\n`, the paragraph separator a blank line. A stray CR otherwise stays in the
     * text as an invisible character. The sentence breaker treats all of them as a line end
     * already, so sentences are unchanged. Linear.
     */
    fun normalizeLineBreaks(text: String): String {
        if (text.none { it == '\r' || it == '\u0085' || it == '\u2028' || it == '\u2029' }) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            when (val c = text[i]) {
                '\r' -> { out.append('\n'); if (i + 1 < text.length && text[i + 1] == '\n') i++ }
                '\u0085', '\u2028' -> out.append('\n')
                '\u2029' -> out.append("\n\n")
                else -> out.append(c)
            }
            i++
        }
        return out.toString()
    }

    /**
     * Heuristic for the "read any machine text file" goal: accept bytes that decode
     * as text (mostly printable, few control/NUL bytes). Lets unknown extensions
     * (.rst, .org, .tex, .ini …) be read while rejecting binaries.
     */
    fun looksLikeText(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        // UTF-16/UTF-32 text is ~half NUL bytes; a BOM tells us it's still text.
        if (hasUnicodeBom(bytes)) return true
        val sample = bytes.take(4096)
        var control = 0
        for (b in sample) {
            val v = b.toInt() and 0xFF
            if (v == 0) return false // NUL without a BOM ⇒ binary
            // Allow tab/newline/carriage-return; count other C0 control chars.
            if (v < 0x09 || (v in 0x0E..0x1F)) control++
        }
        return control < maxOf(1, sample.size / 20) // < 5% suspicious, floor of 1
    }

    private fun hasUnicodeBom(b: ByteArray): Boolean {
        fun at(i: Int) = if (i < b.size) b[i].toInt() and 0xFF else -1
        return (at(0) == 0xEF && at(1) == 0xBB && at(2) == 0xBF) ||       // UTF-8
            (at(0) == 0xFF && at(1) == 0xFE) || (at(0) == 0xFE && at(1) == 0xFF) || // UTF-16
            (at(0) == 0x00 && at(1) == 0x00 && at(2) == 0xFE && at(3) == 0xFF)      // UTF-32 BE
    }

    private fun extensionOf(fileName: String): String =
        fileName.substringAfterLast('.', "").lowercase()

    /**
     * RTF → text: header groups (font/colour tables, stylesheet, info, pictures, fields,
     * headers/footers, footnotes, `{\*…}`) dropped, characters decoded ([rtfChars]), then the
     * remaining control words and braces stripped. Character formatting (`\b`, `\i`, `\ul`,
     * `\strike`, their `0`/`none` forms, `\plain`, group scope) becomes [EmphasisMarks] first.
     */
    private fun rtfToMarked(rtf: String, oldLineBreaks: Boolean = false): String {
        val source = rtfSkipGroups(if (oldLineBreaks) rtf else rtfSourceBreaks(rtf))
        var s = rtfEmphasis(source)
        // Line breaks are control words in RTF; the file's own line ends are not text.
        if (!oldLineBreaks) s = s.replace(RTF_BREAK, "\n")
        s = rtfChars(s, rtfCharset(source))
        s = s.replace(Regex("""\\[a-zA-Z]+-?\d* ?"""), " ")     // control words
        s = s.replace(Regex("""[{}]"""), "") // group braces aren't text (control words left a space)
        s = s.replace(RTF_BACKSLASH, '\\').replace(RTF_OPEN, '{').replace(RTF_CLOSE, '}')
        return EmphasisMarks.tidy(s).replace(Regex("""[ \t]+"""), " ")
            .lineSequence().joinToString("\n") { it.trim() }
            .replace(Regex("""\n{3,}"""), "\n\n").trim()
    }

    /** The document's code page: `\ansicpgN`, else `\mac`/`\pc`/`\pca`, else Windows-1252. */
    private fun rtfCharset(rtf: String): Charset {
        val head = rtf.take(4096)
        val name = RTF_CODEPAGE.find(head)?.groupValues?.get(1)?.let { "windows-$it" }
            ?: when {
                Regex("""\\mac(?![a-z])""").containsMatchIn(head) -> "x-MacRoman"
                Regex("""\\pca(?![a-z])""").containsMatchIn(head) -> "IBM850"
                Regex("""\\pc(?![a-z])""").containsMatchIn(head) -> "IBM437"
                else -> "windows-1252"
            }
        val cp = name.removePrefix("windows-")
        return runCatching { charset(name) }.recoverCatching { charset("cp$cp") }
            .recoverCatching { charset("windows-1252") }.getOrDefault(Charsets.ISO_8859_1)
    }

    private val RTF_CODEPAGE = Regex("""\\ansicpg(\d{3,5})""")

    /**
     * Drops groups that aren't body text: `{\*…}` (ignorable destinations) and [RTF_SKIPPED]
     * ones. Brace-balanced, escapes respected; linear.
     */
    private fun rtfSkipGroups(rtf: String): String {
        val out = StringBuilder(rtf.length)
        var i = 0
        while (i < rtf.length) {
            val c = rtf[i]
            if (c == '\\' && i + 1 < rtf.length) { out.append(rtf, i, i + 2); i += 2; continue }
            if (c == '{' && skippedGroup(rtf, i + 1)) {
                var depth = 0
                while (i < rtf.length) {
                    when (rtf[i]) {
                        '\\' -> i++
                        '{' -> depth++
                        '}' -> if (--depth == 0) break
                    }
                    i++
                }
                i++
                continue
            }
            out.append(c)
            i++
        }
        return out.toString()
    }

    private fun skippedGroup(rtf: String, at: Int): Boolean {
        var i = at
        while (i < rtf.length && (rtf[i] == ' ' || rtf[i] == '\n')) i++
        if (i + 1 >= rtf.length || rtf[i] != '\\') return false
        if (rtf[i + 1] == '*') return true
        var j = i + 1
        while (j < rtf.length && j - i <= 32 && rtf[j].isAsciiLetter()) j++
        return rtf.substring(i + 1, j) in RTF_SKIPPED
    }

    private val RTF_SKIPPED = setOf(
        "fonttbl", "colortbl", "stylesheet", "info", "pict", "object", "listtable", "listoverridetable",
        "rsidtbl", "generator", "xmlnstbl", "themedata", "colorschememapping", "latentstyles", "datastore",
        "filetbl", "revtbl", "fldinst", "header", "headerl", "headerr", "headerf", "footer", "footerl",
        "footerr", "footerf", "footnote", "bkmkstart", "bkmkend", "pgdsctbl",
    )

    /**
     * RTF character escapes → text: `\'hh` bytes in the document's code page (runs decoded
     * together, so multi-byte code pages work), `\uN` Unicode (negative = +65536) followed by
     * `\ucN` fallback characters that are skipped, `\~` no-break space, `\-` optional hyphen
     * (dropped), `\_` hyphen, and `\\ \{ \}` as placeholders that survive the brace strip. Before
     * this, accented letters (`caf\'e9`, `\u233?`) were dropped or read as "?". Linear.
     */
    private fun rtfChars(rtf: String, charset: Charset): String {
        val out = StringBuilder(rtf.length)
        val bytes = java.io.ByteArrayOutputStream()
        fun flush() {
            if (bytes.size() > 0) { out.append(String(bytes.toByteArray(), charset)); bytes.reset() }
        }
        var uc = 1
        var skip = 0
        var i = 0
        while (i < rtf.length) {
            val c = rtf[i]
            val next = if (i + 1 < rtf.length) rtf[i + 1] else ' '
            if (c == '\\' && next == '\'' && i + 3 < rtf.length && isHex(rtf[i + 2]) && isHex(rtf[i + 3])) {
                if (skip > 0) skip-- else bytes.write(rtf.substring(i + 2, i + 4).toInt(16))
                i += 4
                continue
            }
            flush()
            when {
                EmphasisMarks.isMark(c) || c == '\n' -> { out.append(c); i++ }
                c == '{' || c == '}' -> { skip = 0; out.append(c); i++ }
                c == '\\' && next.isAsciiLetter() -> {
                    var j = i + 1
                    while (j < rtf.length && j - i <= 32 && rtf[j].isAsciiLetter()) j++
                    val word = rtf.substring(i + 1, j)
                    val paramStart = j
                    if (j < rtf.length && rtf[j] == '-') j++
                    while (j < rtf.length && j - paramStart <= 10 && rtf[j].isDigit()) j++
                    val param = rtf.substring(paramStart, j).toIntOrNull()
                    if (j < rtf.length && rtf[j] == ' ') j++
                    when {
                        skip > 0 -> skip--
                        word == "u" && param != null -> {
                            out.append((if (param < 0) param + 65536 else param).toChar())
                            skip = uc
                        }
                        word == "uc" && param != null -> uc = param.coerceIn(0, 10)
                        else -> out.append(rtf, i, j)
                    }
                    i = j
                }
                c == '\\' && i + 1 < rtf.length -> {
                    if (skip > 0) skip-- else when (next) {
                        '~' -> out.append('\u00A0')
                        '-' -> {}
                        '_' -> out.append('-')
                        '\\' -> out.append(RTF_BACKSLASH)
                        '{' -> out.append(RTF_OPEN)
                        '}' -> out.append(RTF_CLOSE)
                        else -> out.append(c).append(next)
                    }
                    i += 2
                }
                skip > 0 -> { skip--; i++ }
                else -> { out.append(c); i++ }
            }
        }
        flush()
        return out.toString()
    }

    private fun isHex(c: Char) = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

    // Escaped \\ \{ \} while braces and control words are stripped (Private Use Area).
    private const val RTF_BACKSLASH = '\uE0F0'
    private const val RTF_OPEN = '\uE0F1'
    private const val RTF_CLOSE = '\uE0F2'

    /**
     * Drops the RTF source's own line ends (CR/LF are not text in RTF: a writer wraps the file
     * anywhere, even mid-sentence); a backslash before one is a paragraph mark. Linear.
     */
    private fun rtfSourceBreaks(rtf: String): String {
        if (rtf.indexOf('\n') < 0) return rtf
        val out = StringBuilder(rtf.length)
        var i = 0
        while (i < rtf.length) {
            val c = rtf[i]
            when {
                c == '\\' && i + 1 < rtf.length && rtf[i + 1] == '\n' -> { out.append("\\par "); i += 2 }
                c == '\\' && i + 1 < rtf.length && rtf[i + 1].isAsciiLetter() -> {
                    // A control word: a line end right after it is its delimiter.
                    var j = i + 1
                    while (j < rtf.length && j - i <= 32 && rtf[j].isAsciiLetter()) j++
                    if (j < rtf.length && rtf[j] == '-') j++
                    while (j < rtf.length && rtf[j].isDigit() && j - i <= 48) j++
                    out.append(rtf, i, j)
                    if (j < rtf.length && rtf[j] == '\n') { out.append(' '); j++ }
                    i = j
                }
                c == '\\' && i + 1 < rtf.length -> { out.append(rtf, i, i + 2); i += 2 } // \\, \{, \'…
                c == '\n' -> i++
                else -> { out.append(c); i++ }
            }
        }
        return out.toString()
    }

    /** `\par`, `\line`, `\sect`, `\page` (not `\pard`): a line break. */
    private val RTF_BREAK = Regex("""\\(?:par|line|sect|page)(?![a-zA-Z])-?\d{0,10} ?""")

    /**
     * Replaces RTF emphasis control words with markers (" " + marker, as the control word
     * itself would become a space), tracking `{…}` group scope. Everything else is copied for
     * [rtfToMarked]'s regexes. Linear; control words are length-bounded.
     */
    private fun rtfEmphasis(rtf: String): String {
        val out = StringBuilder(rtf.length)
        var state = BooleanArray(Emphasis.entries.size)
        val stack = ArrayDeque<BooleanArray>()
        fun switchTo(next: BooleanArray) {
            for (e in Emphasis.entries) {
                if (next[e.ordinal] != state[e.ordinal]) {
                    out.append(if (next[e.ordinal]) EmphasisMarks.open(e) else EmphasisMarks.close(e))
                }
            }
            state = next
        }
        var i = 0
        while (i < rtf.length) {
            val c = rtf[i]
            when {
                c == '{' -> { stack.addLast(state.copyOf()); out.append(c); i++ }
                c == '}' -> { out.append(c); stack.removeLastOrNull()?.let(::switchTo); i++ }
                c == '\\' && i + 1 < rtf.length && rtf[i + 1].isAsciiLetter() -> {
                    var j = i + 1
                    while (j < rtf.length && j - i <= 32 && rtf[j].isAsciiLetter()) j++
                    val word = rtf.substring(i + 1, j)
                    val paramStart = j
                    if (j < rtf.length && rtf[j] == '-') j++
                    while (j < rtf.length && j - paramStart <= 10 && rtf[j].isDigit()) j++
                    val param = rtf.substring(paramStart, j)
                    if (j < rtf.length && rtf[j] == ' ') j++
                    val target = RTF_EMPHASIS[word]
                    if (target == null && word != "plain" && word != "ulnone") {
                        out.append(rtf, i, j) // left for the control-word regex
                    } else {
                        val next = state.copyOf()
                        when {
                            word == "plain" -> next.fill(false)
                            word == "ulnone" -> next[Emphasis.UNDERLINE.ordinal] = false
                            else -> next[target!!.ordinal] = param != "0"
                        }
                        out.append(' ')
                        switchTo(next)
                    }
                    i = j
                }
                c == '\\' && i + 1 < rtf.length -> { out.append(rtf, i, i + 2); i += 2 } // \\, \{, \'hh…
                else -> { out.append(c); i++ }
            }
        }
        return out.toString()
    }

    private fun Char.isAsciiLetter() = this in 'a'..'z' || this in 'A'..'Z'

    private val RTF_EMPHASIS = mapOf(
        "b" to Emphasis.BOLD, "i" to Emphasis.ITALIC, "ul" to Emphasis.UNDERLINE,
        "strike" to Emphasis.STRIKETHROUGH, "striked" to Emphasis.STRIKETHROUGH,
    )

    // ── EPUB ─────────────────────────────────────────────────────────────────
    // An EPUB is a ZIP: META-INF/container.xml points to the OPF; the OPF's
    // <spine> lists the reading order of content documents (by manifest id).

    private fun extractEpub(bytes: ByteArray, keepPageTitle: Boolean, oldLineBreaks: Boolean): String {
        val entries = readZip(bytes)
        val opfPath = findOpfPath(entries["META-INF/container.xml"]) ?: return ""
        val opfXml = entries[opfPath]?.toString(Charsets.UTF_8) ?: return ""
        val opfDir = opfPath.substringBeforeLast('/', "")

        val idToHref = manifestHrefs(opfXml)
        val spineOrder = spineIdRefs(opfXml)

        val builder = StringBuilder()
        for (id in spineOrder) {
            val href = idToHref[id] ?: continue
            val fullPath = resolveRelative(opfDir, href).substringBefore('#')
            val doc = entries[fullPath]?.let { decodeText(it, declaredCharset(it)) } ?: continue
            val text = htmlToMarked(doc, keepPageTitle, oldLineBreaks)
            if (text.isNotBlank()) {
                builder.append(text).append("\n\n")
            }
        }
        return builder.toString()
    }

    private fun readZip(bytes: ByteArray): Map<String, ByteArray> {
        val out = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) out[entry.name] = zip.readBytes()
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return out
    }

    private fun findOpfPath(containerXml: ByteArray?): String? {
        val xml = containerXml?.toString(Charsets.UTF_8) ?: return null
        return Regex("""full-path\s*=\s*["']([^"']+)["']""")
            .find(xml)?.groupValues?.get(1)
    }

    private fun manifestHrefs(opfXml: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        Regex("""<item\b[^>]*>""", RegexOption.IGNORE_CASE).findAll(opfXml).forEach { item ->
            val tag = item.value
            val id = Regex("""\bid\s*=\s*["']([^"']+)["']""").find(tag)?.groupValues?.get(1)
            val href = Regex("""\bhref\s*=\s*["']([^"']+)["']""").find(tag)?.groupValues?.get(1)
            if (id != null && href != null) map[id] = decodeEntities(href)
        }
        return map
    }

    private fun spineIdRefs(opfXml: String): List<String> {
        val spine = Regex("""<spine\b[^>]*>(.*?)</spine>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(opfXml)?.groupValues?.get(1) ?: return emptyList()
        return Regex("""<itemref\b[^>]*\bidref\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .findAll(spine).map { it.groupValues[1] }.toList()
    }

    /** Join an OPF-relative href onto the OPF directory, normalizing ".." segments. */
    private fun resolveRelative(baseDir: String, href: String): String {
        val stack = ArrayDeque<String>()
        if (baseDir.isNotEmpty()) baseDir.split('/').forEach { stack.addLast(it) }
        for (part in href.split('/')) {
            when (part) {
                "", "." -> {}
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    // ── HTML/XHTML → text ──────────────────────────────────────────────────────

    fun htmlToText(html: String, keepPageTitle: Boolean = false, oldLineBreaks: Boolean = false): String =
        EmphasisMarks.strip(htmlToMarked(html, keepPageTitle, oldLineBreaks))

    /** [htmlToText] with emphasis tags and inline styles kept as [EmphasisMarks]. */
    internal fun htmlToMarked(html: String, keepPageTitle: Boolean = false, oldLineBreaks: Boolean = false): String {
        var s = EmphasisMarks.sanitize(html)
        // A line break in HTML source is only a space (the page wraps paragraphs anywhere);
        // the breaks a reader sees come from tags (<br>, <p>…), handled below. <pre> keeps its own.
        if (!oldLineBreaks) s = collapseSourceWhitespace(s)
        // Drop script/style bodies entirely.
        s = s.replace(Regex("""<(script|style)\b[^>]*>.*?</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
        // The document's <title> is metadata, never shown: EPUB chapters repeat it (often the
        // chapter heading or the book name), so keeping it read every chapter title twice.
        if (!keepPageTitle) s = s.replace(TITLE_ELEMENT, " ")
        // Footnote markers (#4): a reference glued to the sentence ("bed.1 Then") makes TTS
        // read "bed point one then". Drop the marker, keep everything else.
        s = s.replace(NOTEREF_LINK, "")
        s = s.replace(MARKER_LINK, "")
        s = s.replace(SUP_WRAPPED_LINK, "")
        // Emphasis tags (and inline styles) become markers; the text they wrap stays.
        s = htmlEmphasis(s)
        // Block-level tags become paragraph/line breaks so sentences don't fuse.
        s = s.replace(Regex("""</(p|div|h[1-6]|li|br|tr|section|article|blockquote)\s*>""", RegexOption.IGNORE_CASE), "\n")
        s = s.replace(Regex("""<br\b[^>]*/?>""", RegexOption.IGNORE_CASE), "\n")
        s = s.replace(Regex("""<(p|div|h[1-6]|li|section|article|blockquote)\b[^>]*>""", RegexOption.IGNORE_CASE), "\n")
        // Remove all remaining tags.
        s = s.replace(Regex("""<[^>]+>"""), "")
        s = decodeEntities(s)
        s = EmphasisMarks.tidy(s) // markers hug words, so the whitespace cleanup is unchanged
        // Collapse runs of spaces/tabs; keep paragraph breaks; trim each line.
        s = s.replace(Regex("""[ \t\u00A0\u2002\u2003\u2009\u202F]+"""), " ")
        s = s.lineSequence().joinToString("\n") { it.trim() }
        s = s.replace(Regex("""\n{3,}"""), "\n\n")
        return s.trim()
    }

    /**
     * Runs of HTML whitespace (space, tab, CR, LF, FF) → one space, except inside `<pre>`. Linear:
     * each search starts where the last one ended.
     */
    private fun collapseSourceWhitespace(html: String): String {
        val out = StringBuilder(html.length)
        var i = 0
        while (i < html.length) {
            val pre = PRE_OPEN.find(html, i)
            val preStart = pre?.range?.first ?: html.length
            var space = false
            for (k in i until preStart) {
                val c = html[k]
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\u000C') {
                    if (!space) out.append(' ')
                    space = true
                } else {
                    out.append(c)
                    space = false
                }
            }
            if (pre == null) break
            val preEnd = PRE_CLOSE.find(html, preStart)?.range?.last?.plus(1) ?: html.length
            out.append(html, preStart, preEnd)
            i = preEnd
        }
        return out.toString()
    }

    private val PRE_OPEN = Regex("""<pre\b""", RegexOption.IGNORE_CASE)
    private val PRE_CLOSE = Regex("""</pre\s{0,100}>""", RegexOption.IGNORE_CASE)

    /**
     * Emphasis elements (`b strong i em cite u ins s strike del`) and `span`s whose inline
     * `style` sets bold, italic, underline or line-through become markers; other tags are left.
     * One linear scan; a tag longer than [MAX_TAG] chars is left as text, so an unclosed `<`
     * can't make it scan to the end. Class-based CSS styling isn't resolved.
     */
    internal fun htmlEmphasis(html: String): String {
        if (html.indexOf('<') < 0) return html
        val out = StringBuilder(html.length)
        val spans = ArrayDeque<List<Emphasis>>() // what each open <span> turned on
        var nextGt = -1 // the first '>' at or after the current '<' (moves forward only: linear)
        var i = 0
        while (i < html.length) {
            val lt = html.indexOf('<', i)
            if (lt < 0) { out.append(html, i, html.length); break }
            out.append(html, i, lt)
            if (nextGt <= lt) nextGt = html.indexOf('>', lt + 1).let { if (it < 0) html.length else it }
            val gt = nextGt.takeIf { it < html.length && it <= lt + MAX_TAG }
            if (gt == null) { out.append('<'); i = lt + 1; continue }
            val tag = html.substring(lt + 1, gt)
            val closing = tag.startsWith('/')
            val name = tag.removePrefix("/").takeWhile { it.isLetterOrDigit() }.lowercase()
            val selfClosing = tag.endsWith('/')
            val emphasis = HTML_EMPHASIS[name]
            when {
                emphasis != null && !selfClosing ->
                    out.append(if (closing) EmphasisMarks.close(emphasis) else EmphasisMarks.open(emphasis))
                name == "span" && closing -> spans.removeLastOrNull()?.forEach { out.append(EmphasisMarks.close(it)) }
                name == "span" && !selfClosing -> {
                    val on = styleEmphasis(tag)
                    spans.addLast(on)
                    on.forEach { out.append(EmphasisMarks.open(it)) }
                }
                else -> out.append(html, lt, gt + 1)
            }
            i = gt + 1
        }
        return out.toString()
    }

    /** Emphasis set by a tag's inline `style` attribute. */
    private fun styleEmphasis(tag: String): List<Emphasis> {
        val style = STYLE_ATTR.find(tag)?.groupValues?.get(1)?.lowercase() ?: return emptyList()
        return buildList {
            if (BOLD_STYLE.containsMatchIn(style)) add(Emphasis.BOLD)
            if (ITALIC_STYLE.containsMatchIn(style)) add(Emphasis.ITALIC)
            if (style.contains("underline")) add(Emphasis.UNDERLINE)
            if (style.contains("line-through")) add(Emphasis.STRIKETHROUGH)
        }
    }

    private const val MAX_TAG = 2000
    private val HTML_EMPHASIS = mapOf(
        "b" to Emphasis.BOLD, "strong" to Emphasis.BOLD,
        "i" to Emphasis.ITALIC, "em" to Emphasis.ITALIC, "cite" to Emphasis.ITALIC,
        "u" to Emphasis.UNDERLINE, "ins" to Emphasis.UNDERLINE,
        "s" to Emphasis.STRIKETHROUGH, "strike" to Emphasis.STRIKETHROUGH, "del" to Emphasis.STRIKETHROUGH,
    )
    private val STYLE_ATTR = Regex("""\bstyle\s*=\s*["']([^"']{0,1000})["']""", RegexOption.IGNORE_CASE)
    private val BOLD_STYLE = Regex("""font-weight\s*:\s*(bold|bolder|[6-9]00)""")
    private val ITALIC_STYLE = Regex("""font-style\s*:\s*(italic|oblique)""")

    // A short marker: "1", "12", "[3]", "(4)", "*", "†", "a" (with optional <sup> wrapping).
    private const val MARKER = """\s*(?:<sup\b[^>]*>)?\s*[\[(]?(?:\d{1,3}|[*†‡§¶]{1,3}|[a-z])[\])]?\s*(?:</sup>)?\s*"""
    private val OPTS = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    // Every span below is length-bounded: an unclosed tag in a large chapter must cost a
    // fixed amount of work per position, not a scan to the end of the document.
    /** EPUB 3 / DPUB-ARIA note references, whatever their visible text. */
    private val NOTEREF_LINK = Regex(
        """<a\b[^>]{0,1000}?(?:epub:type|role)\s*=\s*["'][^"'>]{0,200}noteref[^"'>]{0,200}["'][^>]{0,1000}>.{0,200}?</a>""", OPTS,
    )
    /** A link to a fragment (#…) whose only visible text is a footnote marker. */
    private val MARKER_LINK = Regex("""<a\b[^>]{0,1000}?href\s*=\s*["'][^"'>]{0,1000}#[^"'>]{0,1000}["'][^>]{0,1000}>$MARKER</a>""", OPTS)
    /** The page's <title> element (also SVG <title> tooltips; neither is visible text). */
    private val TITLE_ELEMENT = Regex("""<title\b[^>]{0,1000}>.{0,2000}?</title\s*>""", OPTS)
    /** <sup> holding only such a link: <sup><a href="#n1">[1]</a></sup>. */
    private val SUP_WRAPPED_LINK = Regex("""<sup\b[^>]{0,1000}>\s*<a\b[^>]{0,1000}>$MARKER</a>\s*</sup>""", OPTS)

    /**
     * Decode character references in ONE pass, so "&amp;#160;" yields the literal text
     * "&#160;" instead of being decoded twice (#7). Numeric references of any value are
     * decoded (decimal and hex); unknown named ones are left as written.
     */
    internal fun decodeEntities(text: String): String =
        ENTITY.replace(text) { m ->
            val body = m.groupValues[1]
            when {
                body.startsWith("#x", ignoreCase = true) -> codePoint(body.substring(2).toIntOrNull(16))
                body.startsWith("#") -> codePoint(body.substring(1).toIntOrNull())
                else -> NAMED[body]
            } ?: m.value
        }

    private val ENTITY = Regex("""&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z][a-zA-Z0-9]{1,31});""")

    private fun codePoint(cp: Int?): String? =
        if (cp != null && cp in 1..0x10FFFF && cp !in 0xD800..0xDFFF) String(Character.toChars(cp)) else null

    /**
     * Named references: every Latin-1 letter and sign (`&aacute;` `&otilde;` `&iquest;` … all
     * the accents of French, Spanish, Portuguese, Italian, Catalan), the Latin Extended and
     * punctuation names HTML 4 defines, and a few spacing tweaks (no-break spaces as spaces,
     * soft hyphen and zero-width joiners dropped). Unknown names are left as written.
     */
    private val NAMED: Map<String, String> = buildMap {
        LATIN1_NAMES.split(' ').forEachIndexed { i, name -> put(name, (0xA0 + i).toChar().toString()) }
        put("OElig", "Œ"); put("oelig", "œ"); put("Scaron", "Š"); put("scaron", "š"); put("Yuml", "Ÿ")
        put("fnof", "ƒ"); put("circ", "ˆ"); put("tilde", "˜")
        put("ndash", "–"); put("mdash", "—"); put("lsquo", "‘"); put("rsquo", "’"); put("sbquo", "‚")
        put("ldquo", "“"); put("rdquo", "”"); put("bdquo", "„"); put("lsaquo", "‹"); put("rsaquo", "›")
        put("dagger", "†"); put("Dagger", "‡"); put("bull", "•"); put("hellip", "…"); put("permil", "‰")
        put("prime", "′"); put("Prime", "″"); put("oline", "‾"); put("euro", "€"); put("trade", "™")
        put("amp", "&"); put("lt", "<"); put("gt", ">"); put("quot", "\""); put("apos", "'")
        for (space in listOf("nbsp", "ensp", "emsp", "thinsp")) put(space, " ")
        for (gone in listOf("shy", "zwnj", "zwj", "lrm", "rlm")) put(gone, "")
    }

    /** HTML names of U+00A0…U+00FF, in order. */
    private const val LATIN1_NAMES = "nbsp iexcl cent pound curren yen brvbar sect uml copy ordf laquo not shy reg " +
        "macr deg plusmn sup2 sup3 acute micro para middot cedil sup1 ordm raquo frac14 frac12 frac34 iquest " +
        "Agrave Aacute Acirc Atilde Auml Aring AElig Ccedil Egrave Eacute Ecirc Euml Igrave Iacute Icirc Iuml " +
        "ETH Ntilde Ograve Oacute Ocirc Otilde Ouml times Oslash Ugrave Uacute Ucirc Uuml Yacute THORN szlig " +
        "agrave aacute acirc atilde auml aring aelig ccedil egrave eacute ecirc euml igrave iacute icirc iuml " +
        "eth ntilde ograve oacute ocirc otilde ouml divide oslash ugrave uacute ucirc uuml yacute thorn yuml"


    /** Convenience for stream callers. */
    fun extract(fileName: String, input: InputStream): String =
        extract(fileName, input.readBytes())
}
