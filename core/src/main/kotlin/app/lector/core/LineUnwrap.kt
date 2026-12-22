package app.lector.core

/**
 * Joins lines that a hard wrap split in the middle of a paragraph (plain-text books wrapped at
 * ~72 columns, every visual line of a PDF), and keeps the line breaks a writer meant: verse,
 * lists, headings, short lines (D-053). Without this the reader shows ragged half-lines and,
 * because the Android sentence breaker ends a sentence at every line break, TTS pauses in the
 * middle of sentences.
 *
 * A text counts as wrapped only when it looks like it: its usual long-line width (90th
 * percentile) is between [MIN_WRAP] and [MAX_WRAP], hardly any line is much longer, and most
 * long lines end mid-sentence. In a wrapped text, a break is a wrap when the next line's first
 * word would not have fitted on the line. Breaks stay before list items, lone numbers (page
 * numbers), all-caps headings and deeper indents. A block (lines between blank lines) is left
 * alone when most of its breaks are kept anyway, or when its lines start with capitals (verse).
 * A word hyphenated across the break is rejoined (a compound keeps its hyphen); a dialogue
 * dash starts a line. Emphasis markers are carried through and not
 * counted. Linear apart from one sort of the line widths; no regex.
 */
object LineUnwrap {

    /**
     * One source line. [width] is its length as laid out in the source (Markdown passes the
     * raw line, before links are removed); [breakBefore]/[breakAfter] keep the break on that
     * side whatever the width says.
     */
    class Line(
        val text: String,
        val width: Int = visibleLength(text),
        val breakBefore: Boolean = false,
        val breakAfter: Boolean = false,
    )

    /**
     * [text] with its wrapped lines joined; any line ending (CR LF, CR, LF) is read as one.
     * A text that isn't wrapped comes back unchanged.
     */
    fun unwrap(text: String): String {
        val lines = text.lines().map { Line(it.trimEnd()) }
        val soft = wraps(lines)
        return if (soft.none { it }) text else join(lines, soft)
    }

    /** [lines] joined into text: wraps become a space (or nothing), every other break `\n`. */
    fun join(lines: List<Line>): String = join(lines, wraps(lines))

    private fun join(lines: List<Line>, soft: BooleanArray): String {
        val out = StringBuilder()
        val words by lazy { documentWords(lines) }
        for (i in lines.indices) {
            val text = lines[i].text
            if (i > 0 && soft[i - 1]) appendJoined(out, text.trimStart()) { words } else {
                if (i > 0) out.append('\n')
                out.append(text)
            }
        }
        return out.toString()
    }

    /** `soft[i]`: the break after line i is a wrap, to be joined. */
    private fun wraps(lines: List<Line>): BooleanArray {
        val soft = BooleanArray(lines.size)
        val widths = lines.filter { it.text.isNotBlank() }.map { it.width }.toIntArray()
        if (widths.size < MIN_LINES) return soft
        widths.sort()
        val wrap = widths[(widths.size * 9) / 10]
        if (wrap !in MIN_WRAP..MAX_WRAP) return soft
        // A hard wrap leaves (almost) no line wider than its column.
        if (widths.count { it > wrap + wrap / 10 } * 20 > widths.size) return soft
        val near = wrap - wrap / 5 // a wrapped line ends within 20 % of the column

        // Long lines of wrapped prose mostly end mid-sentence; a list of sentences doesn't.
        var long = 0
        var midSentence = 0
        for (i in 0 until lines.lastIndex) {
            if (lines[i].width >= near && lines[i + 1].text.isNotBlank()) {
                long++
                if (!endsSentence(lines[i].text)) midSentence++
            }
        }
        if (long == 0 || midSentence * 2 < long) return soft

        for (i in 0 until lines.lastIndex) soft[i] = isWrap(lines[i], lines[i + 1], near)
        keepVerseBlocks(lines, soft, near)
        return soft
    }

    private fun isWrap(line: Line, next: Line, near: Int): Boolean {
        if (line.breakAfter || next.breakBefore) return false
        if (line.text.isBlank() || next.text.isBlank()) return false
        if (line.width + 1 + firstWordLength(next.text) <= near) return false // the word would have fitted
        if (indentOf(next.text) > indentOf(line.text) + 1) return false // new paragraph or verse indent
        return !startsBlock(next.text.trim())
    }

    /** Within each block of ≥ 3 lines: mostly (⅔) kept breaks or capitalised (¾) line starts → verse, keep all. */
    private fun keepVerseBlocks(lines: List<Line>, soft: BooleanArray, near: Int) {
        var start = 0
        while (start < lines.size) {
            if (lines[start].text.isBlank()) { start++; continue }
            var end = start
            while (end + 1 < lines.size && lines[end + 1].text.isNotBlank()) end++
            val breaks = end - start
            if (breaks >= 2) {
                // Breaks kept for being short lines (not lists or dialogue turns).
                val kept = (start until end).count { lines[it].width + 1 + firstWordLength(lines[it + 1].text) <= near }
                val capitals = (start + 1..end).count { startsUppercase(lines[it].text) }
                // A whole PDF is one block (no blank lines): the kept-breaks test is for stanzas.
                val mostlyKept = breaks < MAX_STANZA && kept * 3 >= breaks * 2
                if (mostlyKept || capitals * 4 >= breaks * 3) {
                    for (i in start until end) soft[i] = false
                }
            }
            start = end + 1
        }
    }

    /**
     * Appends [next] to the line in [out] across a wrap; no space between CJK. A word broken
     * at a hyphen ("exam-⏎ple") loses the hyphen only when the document also has it whole
     * ("example") or the hyphen is soft; otherwise it is a compound and keeps it with no space
     * ("peut-⏎être", "disse-⏎lhe", "dit-⏎il", "well-⏎known").
     */
    private fun appendJoined(out: StringBuilder, next: String, words: () -> Set<String>) {
        while (out.isNotEmpty() && out[out.length - 1] == ' ') out.setLength(out.length - 1)
        val last = lastVisible(out)
        val first = next.firstOrNull { !EmphasisMarks.isMark(it) }
        if (last >= 1 && first != null && (out[last] == '-' || out[last] == SOFT_HYPHEN) &&
            isWordChar(out[last - 1]) && first.isLetter()
        ) {
            val before = wordBefore(out, last)
            val after = next.dropWhile(EmphasisMarks::isMark).takeWhile(::isWordChar)
            if (out[last] == SOFT_HYPHEN || (before + after).lowercase() in words()) out.deleteAt(last)
        } else if (last < 0 || first == null || !(noSpaceScript(out[last]) && noSpaceScript(first))) {
            out.append(' ')
        }
        out.append(next)
    }

    private fun wordBefore(out: StringBuilder, hyphen: Int): String {
        var i = hyphen
        while (i > 0 && (isWordChar(out[i - 1]) || EmphasisMarks.isMark(out[i - 1]))) i--
        return EmphasisMarks.strip(out.substring(i, hyphen))
    }

    /** Every word of the document, lower case (hyphens and apostrophes split words). */
    private fun documentWords(lines: List<Line>): Set<String> {
        val words = HashSet<String>()
        val word = StringBuilder()
        for (line in lines) {
            for (c in line.text) {
                if (isWordChar(c)) word.append(c)
                else if (!EmphasisMarks.isMark(c)) {
                    if (word.isNotEmpty()) words += word.toString().lowercase()
                    word.setLength(0)
                }
            }
            if (word.isNotEmpty()) words += word.toString().lowercase()
            word.setLength(0)
        }
        return words
    }

    /** Letters and combining accents (decomposed "é" is "e" + U+0301). */
    private fun isWordChar(c: Char): Boolean =
        c.isLetter() || Character.getType(c) == Character.NON_SPACING_MARK.toInt()

    private fun lastVisible(out: StringBuilder): Int {
        var i = out.length - 1
        while (i >= 0 && EmphasisMarks.isMark(out[i])) i--
        return if (i >= 0 && out[i] == '\n') -1 else i
    }

    /** Scripts written without spaces between words: a wrap there is no word break. */
    private fun noSpaceScript(c: Char): Boolean = when (Character.UnicodeScript.of(c.code)) {
        Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.THAI, Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER,
        Character.UnicodeScript.MYANMAR -> true
        else -> false
    }

    /** List item, lone number (page number) or all-caps heading: a line that starts on its own. */
    private fun startsBlock(line: String): Boolean {
        val s = EmphasisMarks.strip(line)
        if (s.isEmpty()) return false
        if (s[0] in BULLETS && (s.length == 1 || s[1] == ' ')) return true
        if (s[0] in DIALOGUE_DASHES) { // a speaker's turn: "— Bonjour", "—¿Qué?", "– Sì."
            val c = s.drop(1).trimStart().firstOrNull()
            if (c != null && (c.isUpperCase() || c in "¿¡«\"“")) return true
        }
        var digits = 0
        while (digits < s.length && s[digits].isDigit()) digits++
        if (digits == s.length) return true // only a number
        if (digits in 1..3 && s[digits] in ".)" && (digits + 1 == s.length || s[digits + 1] == ' ')) return true
        if (s.length >= 2 && s[0].isLetter() && s[1] in ".)" && (s.length == 2 || s[2] == ' ')) return true // a) b.
        var letters = 0
        for (c in s) {
            if (c.isLowerCase()) return false
            if (c.isUpperCase()) letters++
        }
        return letters >= 2 // ALL CAPS
    }

    private fun startsUppercase(line: String): Boolean {
        val c = line.firstOrNull { it.isLetter() } ?: return false
        return c.isUpperCase()
    }

    /** Ends with sentence punctuation, maybe followed by closing quotes or brackets. */
    private fun endsSentence(line: String): Boolean {
        var i = line.length - 1
        while (i >= 0 && (line[i].isWhitespace() || EmphasisMarks.isMark(line[i]) || line[i] in CLOSERS)) i--
        return i >= 0 && line[i] in TERMINALS
    }

    /** Columns of the first word; in a script without spaces, of the first character. */
    private fun firstWordLength(line: String): Int {
        var n = 0
        for (c in line.trimStart()) {
            if (c.isWhitespace()) break
            if (EmphasisMarks.isMark(c)) continue
            if (noSpaceScript(c)) return if (n == 0) visibleLength(c.toString()) else n
            n++
        }
        return n
    }

    private fun indentOf(line: String): Int = line.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)

    /** Columns [text] takes in the source: markers none, East Asian wide characters two. */
    fun visibleLength(text: String): Int {
        var n = 0
        for (c in text) if (!EmphasisMarks.isMark(c)) n += if (isWide(c)) 2 else 1
        return n
    }

    private fun isWide(c: Char): Boolean = c in '\u1100'..'\u115F' || c in '\u2E80'..'\uA4CF' ||
        c in '\uAC00'..'\uD7A3' || c in '\uF900'..'\uFAFF' || c in '\uFE30'..'\uFE4F' || c in '\uFF00'..'\uFF60'

    private const val MIN_LINES = 3
    private const val MAX_STANZA = 40
    /** Narrower columns are left alone: short lines are more likely verse than a wrap. */
    private const val MIN_WRAP = 50
    /** Wider "columns" are paragraphs written one per line. */
    private const val MAX_WRAP = 200
    private const val SOFT_HYPHEN = '\u00AD'
    private const val BULLETS = "-*+•·▪‣◦–"
    private const val DIALOGUE_DASHES = "—–―"
    private const val TERMINALS = ".!?…。！？"
    private const val CLOSERS = "\"'”’»›)]}"
}
