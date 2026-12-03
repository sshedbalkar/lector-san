package app.lector.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechTimelineTest {

    // No pauses and 10 chars/s make the arithmetic exact: a sentence of n chars lasts n/10 s.
    private val timeline = SpeechTimeline(ReadingCadence(0, 0), charsPerSecond = 10.0)

    /** [count] sentences of [chars] characters each → each lasts chars/10 seconds at 1.0×. */
    private fun doc(count: Int, chars: Int): Document {
        val sentences = (0 until count).map { i -> Sentence(i, "x".repeat(chars), i * (chars + 1), i * (chars + 1) + chars) }
        return Document(sentences.joinToString(" ") { it.text }, sentences)
    }

    private val twoSecondSentences = doc(count = 100, chars = 20)

    @Test
    fun `estimate includes speech and the cadence pause, scaled by rate`() {
        val withPauses = SpeechTimeline(ReadingCadence(interSentencePauseMs = 200, paragraphPauseMs = 600), charsPerSecond = 10.0)
        val s = Sentence(0, "x".repeat(20), 0, 20)
        assertEquals(2200, withPauses.estimateMs(s, 1.0f))
        assertEquals(1100, withPauses.estimateMs(s, 2.0f))
        assertEquals(2600, withPauses.estimateMs(s.copy(endsParagraph = true), 1.0f))
    }

    @Test
    fun `forward skips land the right number of sentences ahead`() {
        assertEquals(12, timeline.skip(twoSecondSentences, 10, 0, 5, 1.0f)) // 5 s = 2.5 sentences; a tie goes to the earlier start
        assertEquals(15, timeline.skip(twoSecondSentences, 10, 0, 10, 1.0f))
        assertEquals(40, timeline.skip(twoSecondSentences, 10, 0, 60, 1.0f))
    }

    @Test
    fun `backward skips land the right number of sentences behind`() {
        assertEquals(7, timeline.skip(twoSecondSentences, 10, 0, -5, 1.0f))
        assertEquals(5, timeline.skip(twoSecondSentences, 10, 0, -10, 1.0f))
        assertEquals(20, timeline.skip(twoSecondSentences, 50, 0, -60, 1.0f))
    }

    @Test
    fun `faster speech covers more sentences in the same time`() {
        assertEquals(20, timeline.skip(twoSecondSentences, 10, 0, 10, 2.0f))
        assertEquals(0, timeline.skip(twoSecondSentences, 10, 0, -10, 2.0f))
    }

    @Test
    fun `every press moves at least one sentence`() {
        val longSentences = doc(count = 10, chars = 300) // 30 s each
        assertEquals(5, timeline.skip(longSentences, 4, 0, 5, 1.0f))
        assertEquals(3, timeline.skip(longSentences, 4, 0, -5, 1.0f))
    }

    @Test
    fun `skipping back from inside a long sentence restarts it`() {
        val longSentences = doc(count = 10, chars = 300)
        assertEquals(4, timeline.skip(longSentences, 4, offsetInSentence = 150, seconds = -5, rate = 1.0f)) // 15 s in
    }

    @Test
    fun `position inside the current sentence counts toward a forward skip`() {
        // 1.5 s into a 2 s sentence, +5 s → 6.5 s after its start → nearest start is 3 sentences on (6 s).
        assertEquals(13, timeline.skip(twoSecondSentences, 10, offsetInSentence = 15, seconds = 5, rate = 1.0f))
    }

    @Test
    fun `skips clamp at the start and end of the document`() {
        assertEquals(0, timeline.skip(twoSecondSentences, 1, 0, -60, 1.0f))
        assertEquals(0, timeline.skip(twoSecondSentences, 0, 0, -5, 1.0f))
        assertEquals(99, timeline.skip(twoSecondSentences, 95, 0, 60, 1.0f))
        assertEquals(99, timeline.skip(twoSecondSentences, 99, 0, 5, 1.0f))
    }

    @Test
    fun `timeline gives start times, durations and the total`() {
        val t = timeline.timeline(doc(count = 3, chars = 20), 1.0f)
        assertEquals(3, t.sentenceCount)
        assertEquals(listOf(0L, 2000L, 4000L), (0..2).map { t.startOf(it) })
        assertEquals(2000L, t.durationOf(1))
        assertEquals(6000L, t.totalMs)
        assertEquals(3000L, timeline.timeline(doc(count = 3, chars = 20), 2.0f).totalMs)
    }

    @Test
    fun `sentenceAt maps a time to the sentence being spoken, clamped`() {
        val t = timeline.timeline(doc(count = 3, chars = 20), 1.0f)
        assertEquals(0, t.sentenceAt(-5))
        assertEquals(0, t.sentenceAt(1999))
        assertEquals(1, t.sentenceAt(2000))
        assertEquals(2, t.sentenceAt(5999))
        assertEquals(2, t.sentenceAt(60_000))
        assertEquals(0, timeline.timeline(Document("", emptyList()), 1.0f).sentenceAt(10))
    }

    @Test
    fun `empty document and zero seconds are no-ops`() {
        assertEquals(0, timeline.skip(Document("", emptyList()), 0, 0, 10, 1.0f))
        assertEquals(10, timeline.skip(twoSecondSentences, 10, 0, 0, 1.0f))
    }
}
