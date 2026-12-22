package app.lector.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ResumeRemapTest {

    // Old extraction read each chapter's page title before its heading; the current one doesn't.
    private val old = listOf(
        "Chapter One", "Chapter One", "First line.", "Second line.",
        "Chapter Two", "Chapter Two", "Third line.", "Last line.",
    )
    private val current = listOf(
        "Chapter One", "First line.", "Second line.",
        "Chapter Two", "Third line.", "Last line.",
    )

    @Test
    fun `every old position lands on the same sentence`() {
        // old index → current index
        val expected = mapOf(1 to 0, 2 to 1, 3 to 2, 5 to 3, 6 to 4, 7 to 5)
        expected.forEach { (o, c) -> assertEquals("old $o", c, ResumeRemap.remap(old, current, o)) }
    }

    @Test
    fun `a dropped title resumes at the heading that follows it`() {
        assertEquals(0, ResumeRemap.remap(old, current, 0))
        assertEquals(3, ResumeRemap.remap(old, current, 4))
    }

    @Test
    fun `book-name titles different from the headings are dropped cleanly`() {
        val o = listOf("My Book", "Chapter 1", "Text one.", "My Book", "Chapter 2", "Text two.")
        val c = listOf("Chapter 1", "Text one.", "Chapter 2", "Text two.")
        assertEquals(1, ResumeRemap.remap(o, c, 2))
        assertEquals(2, ResumeRemap.remap(o, c, 3)) // the dropped title → next chapter's heading
        assertEquals(3, ResumeRemap.remap(o, c, 5))
    }

    @Test
    fun `a title fused with the first sentence pairs with that sentence`() {
        val o = listOf("My Book First line here.", "Second line.", "My Book Third line.", "Fourth line.")
        val c = listOf("First line here.", "Second line.", "Third line.", "Fourth line.")
        (0..3).forEach { assertEquals(it, ResumeRemap.remap(o, c, it)) }
    }

    @Test
    fun `unchanged text keeps the index`() {
        assertEquals(2, ResumeRemap.remap(current, current, 2))
    }

    @Test
    fun `texts that don't line up keep the index, clamped`() {
        val other = listOf("A.", "B.", "C.")
        assertEquals(1, ResumeRemap.remap(listOf("X.", "Y.", "Z.", "W."), other, 1))
        assertEquals(2, ResumeRemap.remap(listOf("X.", "Y.", "Z.", "W."), other, 3))
        assertEquals(0, ResumeRemap.remap(old, emptyList(), 3))
        assertEquals(2, ResumeRemap.remap(emptyList(), other, 7))
    }

    @Test
    fun `real extraction - headings fused with the next sentence map to their new sentence`() {
        val chapter = { n: String, body: String ->
            "<html><head><title>Chapter $n</title></head><body><h1>Chapter $n</h1><p>$body</p></body></html>"
        }
        val book = listOf(chapter("One", "Alpha here. Beta here."), chapter("Two", "Gamma here. Delta here."))
        val oldText = book.joinToString("\n\n") { TextExtractor.htmlToText(it, keepPageTitle = true) }
        val newText = book.joinToString("\n\n") { TextExtractor.htmlToText(it) }
        val seg = Segmenter()
        val o = seg.segment(oldText)
        val c = seg.segment(newText)
        // Every old sentence lands on the new sentence with the same spoken ending.
        o.sentences.forEach { s ->
            val want = c.sentences.indexOfFirst { n -> s.text.takeLast(11) == n.text.takeLast(11) }
            assertEquals(s.text, want, ResumeRemap.remap(o, c, s.index))
        }
    }

    @Test
    fun `separate title sentences are dropped, later positions move back`() {
        val o = listOf("Chapter One.", "Chapter One.", "Alpha.", "Chapter Two.", "Chapter Two.", "Gamma.")
        val c = listOf("Chapter One.", "Alpha.", "Chapter Two.", "Gamma.")
        assertEquals(3, ResumeRemap.remap(o, c, 5))
        assertEquals(1, ResumeRemap.remap(o, c, 2))
    }

    @Test(timeout = 3000)
    fun `a book of 200,000 sentences remaps quickly`() {
        val big = (0 until 200_000).map { if (it % 50 == 0) "Chapter ${it / 50}" else "Sentence $it." }
        val oldBig = big.flatMap { if (it.startsWith("Chapter")) listOf(it, it) else listOf(it) }
        assertEquals(big.indexOf("Sentence 199999."), ResumeRemap.remap(oldBig, big, oldBig.indexOf("Sentence 199999.")))
    }

    /** Sentences as Android's breaker makes them: a line break always ends one. */
    private fun perLine(text: String): Document {
        var start = 0
        val sentences = text.split('\n').mapNotNull { line ->
            val s = start
            start += line.length + 1
            if (line.isBlank()) null else s to line
        }.mapIndexed { i, (s, line) -> Sentence(i, line, s, s + line.length, false) }
        return Document(text, sentences)
    }

    @Test
    fun `positions in wrapped lines land on the joined sentence`() {
        val old = perLine("It was the best of times, it was\nthe worst of times. It was the age of wis-\ndom.\n\nNext one.")
        val current = perLine("It was the best of times, it was the worst of times. It was the age of wisdom.\n\nNext one.")
        assertEquals(0, ResumeRemap.remapByText(old, current, 0))
        assertEquals(0, ResumeRemap.remapByText(old, current, 1))
        assertEquals(0, ResumeRemap.remapByText(old, current, 2))
        assertEquals(1, ResumeRemap.remapByText(old, current, 3))
    }

    @Test
    fun `old wrapped txt positions follow the extractor change`() {
        val line = "Alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu"
        val src = (List(5) { "$line xi omicron\n$line pi rho sigma." }).joinToString("\n\n")
        val old = perLine(TextExtractor.extract("book.txt", src.toByteArray(), oldLineBreaks = true))
        val current = perLine(TextExtractor.extract("book.txt", src.toByteArray()))
        assertEquals(10, old.sentences.size)
        assertEquals(5, current.sentences.size)
        old.sentences.forEach { assertEquals(it.index / 2, ResumeRemap.remapByText(old, current, it.index)) }
    }
}
