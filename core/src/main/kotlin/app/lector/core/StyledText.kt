package app.lector.core

/** Typographical emphasis kept from a document's formatting, for display only (never spoken). */
enum class Emphasis { BOLD, ITALIC, UNDERLINE, STRIKETHROUGH }

/** [emphasis] applies to `text[start, end)`; offsets are absolute into the document text. */
data class EmphasisSpan(val start: Int, val end: Int, val emphasis: Emphasis)

/** Plain text plus its emphasis. Spans are sorted by start, non-empty, within the text. */
data class StyledText(val text: String, val emphasis: List<EmphasisSpan> = emptyList())

/**
 * Emphasis travels through extraction as in-band marker characters (Private Use Area,
 * U+E100–U+E107: an open and a close per [Emphasis]), so every existing cleanup step (tag
 * stripping, entity decoding, whitespace collapsing) keeps them in the right place without
 * tracking offsets. [parse] turns marked text into [StyledText]; [strip] gives the plain text.
 * Input text is [sanitize]d first so a document can't forge markers.
 */
object EmphasisMarks {

    private const val BASE = 0xE100

    fun open(e: Emphasis): Char = (BASE + e.ordinal * 2).toChar()
    fun close(e: Emphasis): Char = (BASE + e.ordinal * 2 + 1).toChar()

    fun isMark(c: Char): Boolean = c.code in BASE until BASE + Emphasis.entries.size * 2

    private fun emphasisOf(c: Char): Emphasis = Emphasis.entries[(c.code - BASE) / 2]
    private fun isOpen(c: Char): Boolean = (c.code - BASE) % 2 == 0

    /** Removes marker characters that were already in the source (they are never visible text). */
    fun sanitize(text: String): String = if (text.none(::isMark)) text else text.filterNot(::isMark)

    /** The plain text of marked text. */
    fun strip(marked: String): String = sanitize(marked)

    /**
     * Moves markers off whitespace so they hug the text they mark: opens move right past
     * whitespace, closes left. Unmatched closes and empty spans are dropped; spans still open
     * at the end are closed. Afterwards, the
     * plain-text cleanup (collapse spaces, trim lines, squeeze blank lines) works exactly as it
     * would on unmarked text. Linear.
     */
    fun tidy(marked: String): String {
        if (marked.none(::isMark)) return marked
        val out = StringBuilder(marked.length)
        val pendingWs = StringBuilder()
        val pendingOpens = StringBuilder()
        val depth = IntArray(Emphasis.entries.size)
        for (c in marked) {
            when {
                isMark(c) && isOpen(c) -> {
                    depth[emphasisOf(c).ordinal]++
                    pendingOpens.append(c)
                }
                isMark(c) -> {
                    val e = emphasisOf(c)
                    if (depth[e.ordinal] == 0) continue // nothing open to close
                    depth[e.ordinal]--
                    val o = pendingOpens.lastIndexOf(open(e).toString())
                    if (o >= 0) pendingOpens.deleteCharAt(o) // opened and closed with no text: drop
                    else out.append(c) // before the whitespace that follows the text
                }
                c.isWhitespace() -> pendingWs.append(c)
                else -> {
                    out.append(pendingWs).append(pendingOpens).append(c)
                    pendingWs.setLength(0)
                    pendingOpens.setLength(0)
                }
            }
        }
        // Opens with no text after them mark nothing; anything still open closes here, so an
        // unclosed tag can't run on into the next chapter.
        for (e in Emphasis.entries) {
            val owed = depth[e.ordinal] - pendingOpens.count { it == open(e) }
            repeat(owed) { out.append(close(e)) }
        }
        return out.append(pendingWs).toString()
    }

    /**
     * Marked text → [StyledText]. Nested opens of one emphasis count as one span; an unmatched
     * close is ignored; a span still open at the end runs to the end. Linear.
     */
    fun parse(marked: String): StyledText {
        if (marked.none(::isMark)) return StyledText(marked)
        val text = StringBuilder(marked.length)
        val spans = ArrayList<EmphasisSpan>()
        val depth = IntArray(Emphasis.entries.size)
        val start = IntArray(Emphasis.entries.size)
        fun end(e: Emphasis) {
            if (text.length > start[e.ordinal]) spans.add(EmphasisSpan(start[e.ordinal], text.length, e))
        }
        for (c in marked) {
            if (!isMark(c)) { text.append(c); continue }
            val e = emphasisOf(c)
            val i = e.ordinal
            if (isOpen(c)) {
                if (depth[i]++ == 0) start[i] = text.length
            } else if (depth[i] > 0 && --depth[i] == 0) {
                end(e)
            }
        }
        for (e in Emphasis.entries) if (depth[e.ordinal] > 0) end(e)
        spans.sortWith(compareBy({ it.start }, { it.end }, { it.emphasis }))
        return StyledText(text.toString(), spans)
    }
}
