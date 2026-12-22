package app.lector.core

import java.text.BreakIterator
import java.util.Locale

/**
 * Splits raw text into speakable sentences with document-absolute offsets.
 *
 * Pipeline: ICU [BreakIterator] split → abbreviation-merge repair → hard-split
 * of over-long sentences. Offsets stay document-absolute end-to-end so the UI
 * highlights the exact source range while the engine speaks.
 *
 * Why each step exists:
 *  - BreakIterator (UAX-29) is the strong baseline, but it breaks on ". " +
 *    capital, over-splitting "Dr. Smith" / "5 p.m. sharp" into audible stutters.
 *  - The merge step repairs the common cases: TITLE abbreviations
 *    (Dr., Mr.…) always attach to the following name; CONDITIONAL abbreviations
 *    (etc., p.m., no.…) attach only when the next fragment continues the sentence
 *    (starts lowercase or with a digit). Merges are length-capped so a run of
 *    abbreviations can never fuse a whole document into one sentence.
 *  - The hard-split step guarantees no sentence exceeds [maxSpeakChars]. Android
 *    TextToSpeech silently rejects text longer than getMaxSpeechInputLength()
 *    (4000) — an unpunctuated paste would otherwise be dropped without a sound.
 */
class Segmenter(
    private val locale: Locale = Locale.getDefault(),
    /** Upper bound per spoken sentence. Default leaves margin under the 4000 TTS cap. */
    private val maxSpeakChars: Int = 3800,
    /**
     * The rules from before D-054 (English abbreviations only, no quote/dialogue repair):
     * reproduces old sentence numbering to carry saved positions over.
     */
    oldRules: Boolean = false,
) {
    private val romance = !oldRules
    private val titles = if (oldRules) TITLE_ABBREV else TITLE_ABBREV + ROMANCE_TITLE_ABBREV
    private val conditional =
        if (oldRules) CONDITIONAL_ABBREV else CONDITIONAL_ABBREV + ROMANCE_CONDITIONAL_ABBREV

    private data class Span(val text: String, val start: Int, val end: Int)

    fun segment(rawText: String): Document {
        val raw = rawSpans(rawText).let { if (romance) reattachClosers(it, rawText) else it }
        val merged = mergeAbbreviations(raw, rawText)
        val bounded = merged.flatMap { splitLong(it, rawText) }

        val sentences = bounded.mapIndexed { i, span ->
            val gapEnd = if (i + 1 < bounded.size) bounded[i + 1].start else rawText.length
            val gap = if (span.end <= gapEnd) rawText.substring(span.end, gapEnd) else ""
            Sentence(
                index = i,
                text = span.text,
                start = span.start,
                end = span.end,
                endsParagraph = i == bounded.lastIndex || gap.count { it == '\n' } >= 2,
            )
        }
        return Document(rawText, sentences)
    }

    private fun rawSpans(rawText: String): List<Span> {
        val spans = mutableListOf<Span>()
        val iterator = BreakIterator.getSentenceInstance(locale)
        iterator.setText(rawText)
        var start = iterator.first()
        var end = iterator.next()
        while (end != BreakIterator.DONE) {
            val slice = rawText.substring(start, end)
            val trimmed = slice.trim()
            if (trimmed.isNotEmpty()) {
                val leading = slice.indexOfFirst { !it.isWhitespace() }
                val spanStart = start + leading
                spans += Span(trimmed, spanStart, spanStart + trimmed.length)
            }
            start = end
            end = iterator.next()
        }
        return spans
    }

    private fun mergeAbbreviations(spans: List<Span>, rawText: String): List<Span> {
        if (spans.size < 2) return spans
        val out = mutableListOf<Span>()
        var i = 0
        while (i < spans.size) {
            var current = spans[i]
            while (i + 1 < spans.size && shouldMerge(current, spans[i + 1], rawText) &&
                (spans[i + 1].end - current.start) <= MAX_MERGE_CHARS
            ) {
                val next = spans[i + 1]
                current = Span(rawText.substring(current.start, next.end).trim(), current.start, next.end)
                i++
            }
            out += current
            i++
        }
        return out
    }

    /**
     * A closing quote or bracket that the breaker put at the start of the next sentence goes
     * back to the one it closes: French sets a space inside guillemets ("« Quoi ? » dit-il"),
     * and the breaker ends the sentence at "? ". Offsets stay exact; linear.
     */
    private fun reattachClosers(spans: List<Span>, rawText: String): List<Span> {
        if (spans.size < 2) return spans
        val out = ArrayList<Span>(spans.size)
        for (span in spans) {
            val prev = out.lastOrNull()
            if (prev == null || span.text.first() !in CLOSING) { out += span; continue }
            var k = 0
            var closed = 0 // just past the last closer of the leading "» ”" run
            while (k < span.text.length && (span.text[k] in CLOSING || span.text[k] == ' ' || span.text[k] == '\u00A0')) {
                if (span.text[k] in CLOSING) closed = k + 1
                k++
            }
            val closersEnd = span.start + closed
            out[out.lastIndex] = Span(rawText.substring(prev.start, closersEnd), prev.start, closersEnd)
            var restStart = closersEnd
            while (restStart < span.end && rawText[restStart].isWhitespace()) restStart++
            if (restStart < span.end) out += Span(rawText.substring(restStart, span.end), restStart, span.end)
        }
        return out
    }

    /** True when [cur] should not end a sentence given what [nxt] starts with. */
    private fun shouldMerge(cur: Span, nxt: Span, rawText: String): Boolean {
        val current = cur.text
        val next = nxt.text
        if (romance && continuesAfterQuestion(current, next) && rawText.indexOf('\n', cur.end).let { it < 0 || it >= nxt.start }) {
            return true
        }
        val lastWord = current.substringAfterLast(' ').trimStart(*OPENERS).lowercase(Locale.ROOT)
        if (lastWord in titles) return true // Dr. Smith — always attaches to the name
        if (lastWord in conditional) {
            val firstChar = next.firstOrNull() ?: return false
            if (romance && lastWord in ROMAN_NUMBERED && startsRoman(next)) return true
            return firstChar.isLowerCase() || firstChar.isDigit() // "5 p.m. sharp" but not "…p.m. We left."
        }
        return false
    }

    /**
     * "¿Qué vas a hacer? —preguntó." / "« Quoi ? » se demanda-t-il." / "What? he said.": after
     * ? ! … (and closing quotes), a lowercase word or a dash + lowercase word is the same
     * sentence (Spanish/Portuguese/French dialogue tags). Not across a line break (verse).
     */
    private fun continuesAfterQuestion(current: String, next: String): Boolean {
        val end = current.trimEnd().trimEnd(*CLOSING.toCharArray()).trimEnd()
        if (end.isEmpty() || end.last() !in "?!…") return false
        val rest = next.trimStart(*DASHES.toCharArray()).trimStart()
        val c = rest.firstOrNull() ?: return false
        return c.isLowerCase()
    }

    /** [text] starts with a Roman numeral word (I V X L C D M), e.g. "XIX," or "IV ". */
    private fun startsRoman(text: String): Boolean {
        val word = text.takeWhile { it.isLetter() }
        return word.isNotEmpty() && word.length <= 8 && word.all { it in "IVXLCDM" }
    }

    /** Break a span longer than [maxSpeakChars] at word boundaries; offsets stay absolute. */
    private fun splitLong(span: Span, rawText: String): List<Span> {
        if (span.text.length <= maxSpeakChars) return listOf(span)
        val out = mutableListOf<Span>()
        var cursor = span.start
        while (cursor < span.end) {
            var chunkEnd = minOf(cursor + maxSpeakChars, span.end)
            if (chunkEnd < span.end) {
                // Back up to the last whitespace so we never split mid-word.
                val lastSpace = rawText.lastIndexOf(' ', chunkEnd - 1)
                if (lastSpace > cursor) chunkEnd = lastSpace
            }
            val text = rawText.substring(cursor, chunkEnd).trim()
            if (text.isNotEmpty()) {
                val leading = rawText.substring(cursor, chunkEnd).indexOfFirst { !it.isWhitespace() }
                val s = cursor + leading.coerceAtLeast(0)
                out += Span(text, s, s + text.length)
            }
            cursor = chunkEnd
            while (cursor < span.end && rawText[cursor].isWhitespace()) cursor++
        }
        return out.ifEmpty { listOf(span) }
    }

    private companion object {
        const val MAX_MERGE_CHARS = 400

        /** Always followed by a capitalized name — safe to always merge. */
        val TITLE_ABBREV = setOf(
            "mr.", "mrs.", "ms.", "dr.", "prof.", "sr.", "jr.", "st.", "mt.",
            "gen.", "sen.", "rep.", "gov.", "lt.", "col.", "capt.", "sgt.", "rev.",
        )

        /** Merge only when the next fragment continues the sentence (lowercase/digit). */
        val CONDITIONAL_ABBREV = setOf(
            "vs.", "etc.", "e.g.", "i.e.", "a.m.", "p.m.", "no.", "fig.",
            "inc.", "ltd.", "co.", "dept.", "univ.", "assn.", "approx.", "al.",
        )

        /**
         * Spanish, Portuguese, French, Italian, Romanian, Catalan forms of address and titles.
         * Left out: words that also end sentences ("me.", "on.", "fr.").
         */
        val ROMANCE_TITLE_ABBREV = setOf(
            "sr.", "sra.", "sras.", "srta.", "srs.", "sres.", "dra.", "dras.", "dres.", "d.", "dña.", "dª.",
            "profa.", "lic.", "ing.", "arq.", "sto.", "sta.", "fray.", "excmo.", "excma.", "ilmo.", "ilma.",
            "m.", "mm.", "mme.", "mmes.", "mlle.", "mlles.", "mgr.", "ste.", "pr.",
            "sig.", "sigg.", "sig.ra", "sig.na", "dott.", "dott.ssa", "prof.ssa", "avv.", "geom.", "rag.", "mons.",
            "dl.", "dna.", "dnul.", "dlui.", "sf.",
        )

        /** Merge only before lowercase/digit: references, units, "etc." in other languages. */
        val ROMANCE_CONDITIONAL_ABBREV = setOf(
            "pág.", "págs.", "pag.", "pagg.", "pp.", "núm.", "nº.", "n.º", "nr.", "art.", "arts.", "cap.",
            "caps.", "vol.", "vols.", "ed.", "cf.", "cfr.", "ej.", "ex.", "av.", "avda.", "tel.",
            "aprox.", "ecc.", "ca.", "cca.", "obs.", "séc.", "sec.", "s.", "ss.", "a.c.", "d.c.", "a.e.c.",
            "op.", "cit.", "ibid.", "vid.", "cía.", "hnos.", "ltda.", "s.a.", "s.l.", "mín.",
            "máx.", "adj.", "pl.", "fig.", "fl.", "fls.", "ref.", "t.", "lib.",
        )

        /** Also merge before a Roman numeral: "s. XIX", "cap. IV", "vol. II", "séc. XV". */
        val ROMAN_NUMBERED = setOf("s.", "séc.", "sec.", "cap.", "caps.", "vol.", "vols.", "t.", "lib.", "art.")

        const val CLOSING = "»›”’\")]"
        const val DASHES = "—–―"

        /** Opening punctuation before an abbreviation: "(Sr. López", "«Mme. Bovary". */
        val OPENERS = charArrayOf('(', '[', '«', '“', '"', '‘', '\'', '¿', '¡', '—', '–')
    }
}
