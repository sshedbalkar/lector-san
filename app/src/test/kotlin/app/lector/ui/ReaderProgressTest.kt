package app.lector.ui

import app.lector.core.Timeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderProgressTest {

    // Sentence i lasts durations[i] ms.
    private fun timeline(vararg durations: Long) =
        Timeline(LongArray(durations.size + 1).also { for (i in durations.indices) it[i + 1] = it[i] + durations[i] })

    @Test
    fun `first sentence is 0, last is 100`() {
        val t = timeline(100, 100, 100, 100, 100)
        assertEquals(0, progressPercent(t, 0, 5))
        assertEquals(100, progressPercent(t, 4, 5))
        assertEquals(50, progressPercent(t, 2, 5))
    }

    @Test
    fun `weighted by speech time`() {
        // Sentence 1 is long: reaching sentence 2 means most of the book is behind.
        val t = timeline(10, 970, 10, 10)
        assertEquals(1, progressPercent(t, 1, 4)) // 10 / 990 → floor 1 (not 0 once past the start)
        assertEquals(98, progressPercent(t, 2, 4)) // 980 / 990
    }

    @Test
    fun `0 only at the start and 100 only at the end, in a long book`() {
        val t = timeline(*LongArray(10_000) { 100 })
        assertEquals(1, progressPercent(t, 1, 10_000)) // 0.01 % read still shows progress
        assertEquals(99, progressPercent(t, 9_998, 10_000)) // 99.99 % is not done
        assertEquals(100, progressPercent(t, 9_999, 10_000))
    }

    @Test
    fun `tiny documents`() {
        assertEquals(0, progressPercent(timeline(100), 0, 1)) // one sentence: start wins
        assertEquals(0, progressPercent(timeline(100, 100), 0, 2))
        assertEquals(100, progressPercent(timeline(100, 100), 1, 2))
        assertNull(progressPercent(null, 0, 0)) // empty document
    }

    @Test
    fun `out-of-range sentence is clamped`() {
        val t = timeline(100, 100, 100)
        assertEquals(0, progressPercent(t, -5, 3))
        assertEquals(100, progressPercent(t, 99, 3))
    }

    @Test
    fun `falls back to sentence count without a usable timeline`() {
        assertEquals(50, progressPercent(null, 5, 11))
        assertEquals(50, progressPercent(timeline(100, 100), 5, 11)) // timeline of another document
        assertEquals(50, progressPercent(timeline(0, 0, 0), 1, 3)) // zero-length estimates
        assertEquals(99, progressPercent(timeline(100, 0, 0, 0), 2, 4)) // same start as the last: still not 100
    }

    @Test
    fun `page input accepts only pages in range`() {
        assertEquals(1, parseInRange("1", 1..12))
        assertEquals(12, parseInRange(" 12 ", 1..12))
        assertEquals(7, parseInRange("007", 1..12))
        assertNull(parseInRange("0", 1..12))
        assertNull(parseInRange("13", 1..12))
        assertNull(parseInRange("", 1..12))
        assertNull(parseInRange("abc", 1..12))
        assertNull(parseInRange("-1", 1..12))
        assertNull(parseInRange("99999999999", 1..12)) // overflows Int
    }

    @Test
    fun `percent input accepts 0 to 100`() {
        assertEquals(0, parseInRange("0", 0..100))
        assertEquals(100, parseInRange("100", 0..100))
        assertNull(parseInRange("101", 0..100))
        assertNull(parseInRange("50.5", 0..100))
        assertNull(parseInRange("50%", 0..100))
    }

    @Test
    fun `percent ends go to the first and last sentence`() {
        val t = timeline(*LongArray(500) { 100 })
        assertEquals(0, sentenceForPercent(t, 0, 500))
        assertEquals(499, sentenceForPercent(t, 100, 500))
        assertEquals(0, sentenceForPercent(t, -3, 500)) // clamped
        assertEquals(499, sentenceForPercent(t, 250, 500))
    }

    @Test
    fun `going to a percent lands where that percent shows`() {
        val evenly = timeline(*LongArray(1_000) { 100 })
        val uneven = timeline(*LongArray(1_000) { i -> (i % 7 + 1) * 37L })
        for (t in listOf(evenly, uneven)) {
            for (p in 0..100) {
                val s = sentenceForPercent(t, p, 1_000)!!
                assertEquals("p=$p", p, progressPercent(t, s, 1_000))
                // Earliest such sentence: the one before reads less.
                if (s > 0) assertTrue("p=$p", progressPercent(t, s - 1, 1_000)!! < p)
            }
        }
    }

    @Test
    fun `few sentences go to the nearest, earlier on a tie`() {
        val t = timeline(100, 100, 100) // reads 0 %, 50 %, 100 %
        assertEquals(0, sentenceForPercent(t, 20, 3))
        assertEquals(0, sentenceForPercent(t, 25, 3)) // tie → earlier
        assertEquals(1, sentenceForPercent(t, 30, 3))
        assertEquals(1, sentenceForPercent(t, 75, 3)) // tie → earlier
        assertEquals(2, sentenceForPercent(t, 76, 3))
        assertEquals(0, sentenceForPercent(timeline(100), 100, 1)) // one sentence
        assertNull(sentenceForPercent(null, 50, 0)) // empty document
    }

    @Test
    fun `percent jump works without a timeline`() {
        assertEquals(5, sentenceForPercent(null, 50, 11))
        assertEquals(10, sentenceForPercent(null, 100, 11))
    }
}
