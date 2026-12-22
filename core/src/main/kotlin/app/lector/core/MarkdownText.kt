package app.lector.core

/**
 * Markdown → speakable text (GitHub issue #9). TTS engines read syntax literally
 * ("asterisk asterisk wonderful app"), so the markup is removed and only the words a
 * reader would see on a rendered page are kept. Deliberately conservative: emphasis
 * markers must hug a word (`**word**`), so `2 * 3`, `snake_case_names` and other
 * plain text stay exactly as written. Not a full CommonMark parser, and it does not
 * need to be: the output is listened to, not rendered.
 */
object MarkdownText {

    fun toSpeakable(markdown: String): String = EmphasisMarks.strip(toMarked(markdown))

    /**
     * [toSpeakable] with `**bold**`, `*italic*`, `~~strike~~` kept as [EmphasisMarks]. With
     * [unwrap], hard-wrapped paragraph lines are joined ([LineUnwrap], D-053); headings, list
     * items, table rows, code and hard breaks (two trailing spaces or `\`) keep their lines.
     */
    fun toMarked(markdown: String, unwrap: Boolean = true): String {
        val lines = mutableListOf<LineUnwrap.Line>()
        var inFence = false
        var breakNext = false // the line before was dropped markup: don't join across it
        for (raw in EmphasisMarks.sanitize(markdown).replace("\r\n", "\n").replace('\r', '\n').lineSequence()) {
            if (FENCE.matches(raw)) { inFence = !inFence; breakNext = true; continue } // drop the ``` line itself
            if (inFence) { // code text is kept verbatim
                lines += LineUnwrap.Line(raw, breakBefore = true, breakAfter = true)
                continue
            }
            val line = blockLine(raw)
            if (line == null) { breakNext = true; continue }
            val structural = HEADING.containsMatchIn(raw) || raw.trimStart().startsWith("|")
            val hardBreak = raw.endsWith("  ") || raw.trimEnd().endsWith('\\') && !raw.trimEnd().endsWith("\\\\")
            val text = if (hardBreak && unwrap) line.trimEnd().removeSuffix("\\") else line
            lines += LineUnwrap.Line(
                inline(text),
                width = raw.trimEnd().length,
                breakBefore = breakNext || structural || LIST_ITEM.containsMatchIn(raw),
                breakAfter = structural || hardBreak,
            )
            breakNext = false
        }
        val joined = if (unwrap) LineUnwrap.join(lines) else lines.joinToString("\n") { it.text }
        return joined
            .lineSequence().joinToString("\n") { it.trim() }
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    /** Strips line-level markers; returns null for lines that carry no readable text. */
    private fun blockLine(line: String): String? {
        if (REF_DEFINITION.matches(line) || RULE.matches(line) || SETEXT.matches(line) || TABLE_RULE.matches(line)) {
            return null
        }
        var s = line
        s = FOOTNOTE_DEFINITION.replace(s, "")
        s = HEADING.replace(s, "").replace(HEADING_CLOSE, "")
        s = QUOTE.replace(s, "")
        s = BULLET.replace(s, "")
        s = TASK_BOX.replace(s, "")
        if (s.trimStart().startsWith("|")) s = s.trim().trim('|').replace(Regex("""\s*\|\s*"""), ", ")
        return s
    }

    private fun inline(line: String): String {
        // Protect backslash escapes so "\*" survives as a literal "*".
        var s = ESCAPE.replace(line) { (ESCAPE_BASE + it.groupValues[1][0].code).toChar().toString() }
        s = IMAGE.replace(s, "$1")
        s = LINK.replace(s, "$1")
        s = REF_LINK.replace(s, "$1")
        s = FOOTNOTE_REF.replace(s, "")
        if (s.length <= LONG_LINE) s = CODE.replace(s, "$1")
        if (s.length > LONG_LINE) {
            // A single enormous line (minified or hostile input): pair-matching would cost
            // far more than it is worth, so just drop the paired markers in one pass.
            s = s.replace("**", "").replace("__", "").replace("~~", "").replace("`", "")
        } else repeat(2) { // twice, for nesting like ***both*** or **bold _and italic_**
            s = BOLD_STAR.replace(s, BOLD)
            s = BOLD_UNDER.replace(s, BOLD)
            s = STRIKE.replace(s, STRUCK)
            s = ITALIC_STAR.replace(s, ITALIC)
            s = ITALIC_UNDER.replace(s, ITALIC)
        }
        return s.map { if (it.code in ESCAPE_BASE..ESCAPE_BASE + 0x7F) (it.code - ESCAPE_BASE).toChar() else it }
            .joinToString("")
    }

    // Spans are length-bounded ({1,300} etc.): a long line of unmatched markers must cost
    // linear time, not quadratic. Real emphasis and link text are far shorter.

    /** Lines longer than this skip pair-matching (see [inline]); real paragraphs are far shorter. */
    private const val LONG_LINE = 20_000

    // Replacements: the text between emphasis markers ("$1" wrapped in EmphasisMarks).
    private val BOLD = wrap(Emphasis.BOLD)
    private val ITALIC = wrap(Emphasis.ITALIC)
    private val STRUCK = wrap(Emphasis.STRIKETHROUGH)
    private fun wrap(e: Emphasis) = "${EmphasisMarks.open(e)}$1${EmphasisMarks.close(e)}"

    // Private Use Area block used as a placeholder for escaped ASCII punctuation.
    private const val ESCAPE_BASE = 0xE000

    private val FENCE = Regex("""^\s{0,3}(```|~~~).*$""")
    private val REF_DEFINITION = Regex("""^\s{0,3}\[(?!\^)[^\]]+]:\s*\S+.*$""")
    private val FOOTNOTE_DEFINITION = Regex("""^\s{0,3}\[\^[^\]]+]:\s*""")
    private val RULE = Regex("""^\s{0,3}([-*_])(\s*\1){2,}\s*$""")
    private val SETEXT = Regex("""^\s{0,3}=+\s*$""")
    private val TABLE_RULE = Regex("""^\s*\|?\s*:?-{3,}:?\s*(\|\s*:?-{3,}:?\s*)*\|?\s*$""")
    private val HEADING = Regex("""^\s{0,3}#{1,6}\s+""")
    private val HEADING_CLOSE = Regex("""\s+#+\s*$""")
    private val QUOTE = Regex("""^\s{0,3}(>\s?)+""")
    private val BULLET = Regex("""^\s*[-*+]\s+""")
    private val LIST_ITEM = Regex("""^\s{0,12}([-*+]|\d{1,9}[.)])\s""")
    private val TASK_BOX = Regex("""^\[[ xX]]\s+""")

    private val ESCAPE = Regex("""\\([\\`*_{}\[\]()#+\-.!|~>])""")
    private val IMAGE = Regex("""!\[([^\]]{0,500})]\([^)]{0,2000}\)""")
    private val LINK = Regex("""\[([^\]^][^\]]{0,500})]\([^)]{0,2000}\)""")
    private val REF_LINK = Regex("""\[([^\]^][^\]]{0,500})]\[[^\]]{0,200}]""")
    private val FOOTNOTE_REF = Regex("""\[\^[^\]]+]""")
    private val CODE = Regex("""`{1,3}([^`]{1,500}?)`{1,3}""")
    private val BOLD_STAR = Regex("""\*\*(?=\S)(.{1,300}?)(?<=\S)\*\*""")
    private val BOLD_UNDER = Regex("""(?<!\w)__(?=\S)(.{1,300}?)(?<=\S)__(?!\w)""")
    private val STRIKE = Regex("""~~(?=\S)(.{1,300}?)(?<=\S)~~""")
    private val ITALIC_STAR = Regex("""(?<![\w*])\*(?=[^\s*])(.{1,300}?)(?<=[^\s*])\*(?![\w*])""")
    private val ITALIC_UNDER = Regex("""(?<!\w)_(?=[^\s_])(.{1,300}?)(?<=[^\s_])_(?!\w)""")
}
