package app.lector.core

/**
 * One speakable sentence within a document.
 *
 * @property index position in reading order (0-based)
 * @property text the sentence text as spoken
 * @property start absolute offset of the first char in the original document
 * @property end absolute offset after the last char in the original document
 * @property endsParagraph true when a paragraph break follows this sentence
 */
data class Sentence(
    val index: Int,
    val text: String,
    val start: Int,
    val end: Int,
    val endsParagraph: Boolean = false,
)

/**
 * A segmented document ready for playback. [emphasis] (absolute offsets into [rawText], sorted
 * by start) is the document's bold/italic/underline/strikethrough, for display.
 */
data class Document(
    val rawText: String,
    val sentences: List<Sentence>,
    val emphasis: List<EmphasisSpan> = emptyList(),
) {
    val isEmpty: Boolean get() = sentences.isEmpty()

    // Per-sentence spans, built once on first use: each span is clipped to every sentence it
    // covers. Linear in spans + covered sentences.
    private val bySentence: Array<List<EmphasisSpan>> by lazy {
        val out = Array<MutableList<EmphasisSpan>?>(sentences.size) { null }
        for (span in emphasis) {
            var i = firstSentenceEndingAfter(span.start)
            while (i < sentences.size && sentences[i].start < span.end) {
                val s = sentences[i]
                val from = maxOf(span.start, s.start) - s.start
                val to = minOf(span.end, s.end) - s.start
                if (to > from) (out[i] ?: ArrayList<EmphasisSpan>().also { out[i] = it }).add(EmphasisSpan(from, to, span.emphasis))
                i++
            }
        }
        Array(sentences.size) { out[it] ?: emptyList() }
    }

    /** Emphasis of sentence [index], offsets relative to its [Sentence.text]. */
    fun emphasisOf(index: Int): List<EmphasisSpan> =
        if (emphasis.isEmpty()) emptyList() else bySentence.getOrNull(index) ?: emptyList()

    private fun firstSentenceEndingAfter(offset: Int): Int {
        var lo = 0
        var hi = sentences.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (sentences[mid].end <= offset) lo = mid + 1 else hi = mid
        }
        return lo
    }
}
