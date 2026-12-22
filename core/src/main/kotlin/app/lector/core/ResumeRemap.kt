package app.lector.core

/**
 * Carries a resume position (a sentence index) from an older extraction of a document to the
 * current one, when extraction has since stopped producing some sentences (D-047: page
 * `<title>`s, one per EPUB chapter). Without this, every dropped sentence before the saved
 * place shifts it forward, and the book resumes ahead of where the reader stopped.
 *
 * The current sentences are the old ones minus the dropped ones, in order, so the two lists
 * are aligned from the end: equal sentences pair up; an old sentence with no partner was
 * dropped and maps to the next surviving sentence. Aligning from the end pairs a chapter
 * heading with itself rather than with the dropped page title of the same wording, which
 * comes first. A title that the old text fused with the next sentence (a heading has no full
 * stop, so the segmenter joins "Chapter One⏎Chapter One⏎⏎First line.") pairs with that
 * sentence, because the old one ends with the new one. Whitespace runs compare as one space.
 */
object ResumeRemap {

    /** Below this share of current sentences matched, the texts are not "old minus a few": keep the index. */
    private const val MIN_MATCHED = 0.8

    /** The index in [current] for the sentence at [oldIndex] in [old]. Linear time. */
    fun remap(oldSentences: List<String>, currentSentences: List<String>, oldIndex: Int): Int {
        if (currentSentences.isEmpty()) return 0
        val fallback = oldIndex.coerceIn(0, currentSentences.lastIndex)
        if (oldSentences.isEmpty() || oldIndex !in oldSentences.indices) return fallback
        if (oldSentences == currentSentences) return oldIndex
        val old = oldSentences.map(::squeeze)
        val current = currentSentences.map(::squeeze)

        val target = IntArray(old.size)
        var j = current.lastIndex
        var matched = 0
        for (o in old.indices.reversed()) {
            if (j >= 0 && (old[o] == current[j] || old[o].endsWith(" " + current[j]))) {
                target[o] = j
                j--
                matched++
            } else {
                target[o] = j + 1 // dropped: resume at the next sentence that survived
            }
        }
        if (matched < current.size * MIN_MATCHED) return fallback
        return target[oldIndex].coerceIn(0, current.lastIndex)
    }

    /** Collapse every whitespace run to one space (linear, no regex). */
    private fun squeeze(s: String): String {
        val b = StringBuilder(s.length)
        var space = false
        for (ch in s.trim()) {
            if (ch.isWhitespace()) space = true
            else {
                if (space) b.append(' ')
                space = false
                b.append(ch)
            }
        }
        return b.toString()
    }

    fun remap(old: Document, current: Document, oldIndex: Int): Int =
        remap(old.sentences.map { it.text }, current.sentences.map { it.text }, oldIndex)

    /**
     * For a text whose words stayed and whose line breaks changed (D-053: wrapped lines joined,
     * so several old sentences became one): the current sentence holding the old sentence's
     * first character. Characters are counted without whitespace and hyphens (a rejoined
     * "exam-⏎ple"), so both texts count alike; if their counts still differ, the position is
     * scaled. Linear.
     */
    fun remapByText(old: Document, current: Document, oldIndex: Int): Int {
        if (current.sentences.isEmpty()) return 0
        if (oldIndex !in old.sentences.indices) return oldIndex.coerceIn(0, current.sentences.lastIndex)
        val oldTotal = counted(old.rawText, old.rawText.length)
        val total = counted(current.rawText, current.rawText.length)
        val oldAt = counted(old.rawText, old.sentences[oldIndex].start)
        val at = if (oldTotal == total || oldTotal == 0) oldAt else (oldAt.toLong() * total / oldTotal).toInt()
        // First sentence that ends after `at` counted characters.
        var seen = 0
        var pos = 0
        for (s in current.sentences) {
            seen += countedIn(current.rawText, pos, s.end)
            pos = s.end
            if (seen > at) return s.index
        }
        return current.sentences.lastIndex
    }

    private fun counted(text: String, end: Int): Int = countedIn(text, 0, end)

    private fun countedIn(text: String, from: Int, to: Int): Int {
        var n = 0
        for (i in from until to) if (!text[i].isWhitespace() && text[i] != '-' && text[i] != '\u00AD') n++
        return n
    }
}
