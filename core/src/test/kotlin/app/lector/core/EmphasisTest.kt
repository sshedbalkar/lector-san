package app.lector.core

import app.lector.core.Emphasis.BOLD
import app.lector.core.Emphasis.ITALIC
import app.lector.core.Emphasis.STRIKETHROUGH
import app.lector.core.Emphasis.UNDERLINE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmphasisTest {

    private fun o(e: Emphasis) = EmphasisMarks.open(e)
    private fun c(e: Emphasis) = EmphasisMarks.close(e)

    /** The emphasised substrings of [styled], as (text, emphasis). */
    private fun marked(styled: StyledText) = styled.emphasis.map { styled.text.substring(it.start, it.end) to it.emphasis }

    private fun html(s: String) = EmphasisMarks.parse(TextExtractor.extractMarked("page.html", s.toByteArray()))
    private fun md(s: String) = TextExtractor.extractStyled("notes.md", s.toByteArray())
    private fun rtf(s: String) = TextExtractor.extractStyled("note.rtf", s.toByteArray())

    // ── Markers ───────────────────────────────────────────────────────────────

    @Test
    fun `parse turns markers into spans over the plain text`() {
        val s = EmphasisMarks.parse("a ${o(BOLD)}bold${c(BOLD)} and ${o(ITALIC)}it${c(ITALIC)}.")
        assertEquals("a bold and it.", s.text)
        assertEquals(listOf("bold" to BOLD, "it" to ITALIC), marked(s))
    }

    @Test
    fun `nested opens of one emphasis are one span, overlaps kept, strays ignored`() {
        val s = EmphasisMarks.parse("${c(ITALIC)}${o(BOLD)}x${o(BOLD)}y${c(BOLD)}${o(ITALIC)}z${c(BOLD)}w${c(ITALIC)}")
        assertEquals("xyzw", s.text)
        assertEquals(listOf("xyz" to BOLD, "zw" to ITALIC), marked(s))
    }

    @Test
    fun `an unclosed span runs to the end`() {
        assertEquals(listOf("tail" to UNDERLINE), marked(EmphasisMarks.parse("${o(UNDERLINE)}tail")))
    }

    @Test
    fun `tidy moves markers onto the words and closes what is left open`() {
        val t = EmphasisMarks.tidy("a ${o(BOLD)} b ${c(BOLD)} c ${o(ITALIC)}  ${c(ITALIC)} d ${o(STRIKETHROUGH)}e ")
        assertEquals("a  ${o(BOLD)}b${c(BOLD)}  c    d ${o(STRIKETHROUGH)}e${c(STRIKETHROUGH)} ", t)
    }

    @Test
    fun `text without markers is returned as is`() {
        val text = "Plain."
        assertTrue(EmphasisMarks.tidy(text) === text)
        assertEquals(StyledText(text), EmphasisMarks.parse(text))
    }

    @Test(timeout = 3000)
    fun `marker handling is linear`() {
        val big = "${o(BOLD)} word ${c(BOLD)} ".repeat(200_000)
        assertEquals(200_000, EmphasisMarks.parse(EmphasisMarks.tidy(big)).emphasis.size)
    }

    // ── HTML / EPUB ───────────────────────────────────────────────────────────

    @Test
    fun `html emphasis tags become spans`() {
        val s = html("<p>A <b>bold</b>, <strong>strong</strong>, <i>it</i>, <em>em</em>, <u>under</u>, <s>gone</s>, <del>del</del>.</p>")
        assertEquals("A bold, strong, it, em, under, gone, del.", s.text)
        assertEquals(
            listOf("bold" to BOLD, "strong" to BOLD, "it" to ITALIC, "em" to ITALIC, "under" to UNDERLINE, "gone" to STRIKETHROUGH, "del" to STRIKETHROUGH),
            marked(s),
        )
    }

    @Test
    fun `span inline styles are honoured and closed at their own end tag`() {
        val s = html(
            """<p><span style="font-weight: 700">heavy <span class="x">still</span></span> plain """ +
                """<span style="font-style:italic; text-decoration: underline line-through">all</span>.</p>""",
        )
        assertEquals("heavy still plain all.", s.text)
        assertEquals(listOf("heavy still" to BOLD, "all" to ITALIC, "all" to UNDERLINE, "all" to STRIKETHROUGH), marked(s))
    }

    @Test
    fun `similar tag names are not emphasis`() {
        val s = html("<section><sup>2</sup><br/><ul><li>item</li></ul><img src='a'/><big>big</big></section>")
        assertEquals(emptyList<EmphasisSpan>(), s.emphasis)
    }

    @Test
    fun `emphasis never changes the plain text`() {
        val src = "<p> <b> Lead </b>in <i>mid</i>dle and <em>end. </em></p>\n<p><b></b>Next <u>line</u></p>"
        val s = html(src)
        assertEquals(TextExtractor.htmlToText(src.replace(Regex("</?(b|i|em|u)>"), "")), s.text)
        assertEquals("Lead in middle and end.\n\nNext line", s.text)
        assertEquals(listOf("Lead" to BOLD, "mid" to ITALIC, "end." to ITALIC, "line" to UNDERLINE), marked(s))
    }

    @Test
    fun `marker characters already in a document are dropped`() {
        val s = html("<p>x${o(BOLD)}y${c(BOLD)}z</p>")
        assertEquals("xyz", s.text)
        assertEquals(emptyList<EmphasisSpan>(), s.emphasis)
        assertEquals("ab", TextExtractor.extractStyled("a.txt", "a${o(ITALIC)}b".toByteArray()).text)
    }

    @Test(timeout = 3000)
    fun `hostile html stays linear`() {
        // The emphasis scan itself (the later generic tag-stripping regex is a separate matter).
        TextExtractor.htmlEmphasis("<" + "<b ".repeat(200_000))
        TextExtractor.htmlEmphasis("<span style='" + "font-weight:bold;".repeat(20_000) + "'>x")
        html("<b>".repeat(100_000) + "x" + "</span>".repeat(100_000))
    }

    // ── Markdown, RTF ─────────────────────────────────────────────────────────

    @Test
    fun `markdown emphasis becomes spans, code and arithmetic untouched`() {
        val s = md("A **bold** and *it* and _it2_ and ~~gone~~ and ***both***, 2 * 3 * 4, snake_case_name.")
        assertEquals("A bold and it and it2 and gone and both, 2 * 3 * 4, snake_case_name.", s.text)
        assertEquals(
            listOf("bold" to BOLD, "it" to ITALIC, "it2" to ITALIC, "gone" to STRIKETHROUGH, "both" to BOLD, "both" to ITALIC),
            marked(s),
        )
    }

    @Test
    fun `rtf character formatting becomes spans with group scope`() {
        val s = rtf("""{\rtf1 Plain {\b bold \i both\i0 } after \ul under\ulnone  end \strike x\strike0  \b B\plain  P.}""")
        assertEquals("Plain bold both after under end x B P.", s.text)
        assertEquals(
            listOf("bold both" to BOLD, "both" to ITALIC, "under" to UNDERLINE, "x" to STRIKETHROUGH, "B" to BOLD),
            marked(s),
        )
    }

    // ── Document ──────────────────────────────────────────────────────────────

    @Test
    fun `document gives each sentence its emphasis, relative and clipped`() {
        val styled = md("One **two. Three** four. *Five.*")
        val doc = Segmenter().segment(styled.text).copy(emphasis = styled.emphasis)
        assertEquals(3, doc.sentences.size)
        fun of(i: Int) = doc.emphasisOf(i).map { doc.sentences[i].text.substring(it.start, it.end) to it.emphasis }
        assertEquals(listOf("two." to BOLD), of(0))
        assertEquals(listOf("Three" to BOLD), of(1))
        assertEquals(listOf("Five." to ITALIC), of(2))
        assertEquals(emptyList<EmphasisSpan>(), doc.emphasisOf(99))
    }
}
