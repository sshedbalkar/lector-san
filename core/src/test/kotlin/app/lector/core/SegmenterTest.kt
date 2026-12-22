package app.lector.core

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmenterTest {

    private val segmenter = Segmenter(Locale.US)

    @Test
    fun `splits simple sentences with correct offsets`() {
        val text = "Hello world. This is Lector."
        val doc = segmenter.segment(text)
        assertEquals(2, doc.sentences.size)
        assertEquals("Hello world.", doc.sentences[0].text)
        assertEquals("This is Lector.", doc.sentences[1].text)
        // Offsets must map back into the original text exactly.
        doc.sentences.forEach { s ->
            assertEquals(s.text, text.substring(s.start, s.end))
        }
    }

    @Test
    fun `handles common abbreviations without over-splitting`() {
        val doc = segmenter.segment("Dr. Smith arrived at 5 p.m. sharp. Everyone stood.")
        assertEquals(2, doc.sentences.size)
        assertEquals("Dr. Smith arrived at 5 p.m. sharp.", doc.sentences[0].text)
        assertEquals("Everyone stood.", doc.sentences[1].text)
        // Merged offsets must still map back into the source exactly.
        doc.sentences.forEach { s -> assertEquals(s.text, doc.rawText.substring(s.start, s.end)) }
    }

    @Test
    fun `conditional abbreviation does not merge across a real sentence boundary`() {
        // "p.m." followed by a capitalized new sentence must NOT merge.
        val doc = segmenter.segment("We left at 5 p.m. We were late.")
        assertEquals(2, doc.sentences.size)
        assertEquals("We left at 5 p.m.", doc.sentences[0].text)
        assertEquals("We were late.", doc.sentences[1].text)
    }

    @Test
    fun `no dot merges only when a number follows`() {
        val doc = segmenter.segment("Meeting in room no. 5 today. Bring notes.")
        assertEquals(2, doc.sentences.size)
        assertEquals("Meeting in room no. 5 today.", doc.sentences[0].text)
    }

    @Test
    fun `sentence-ending capital letter is not swallowed by the next`() {
        // Regression guard: no single-initial over-merge.
        val doc = segmenter.segment("My favorite grade is A. It feels great.")
        assertEquals(2, doc.sentences.size)
        assertEquals("It feels great.", doc.sentences[1].text)
    }

    @Test
    fun `over-long unpunctuated text is hard-split under the speak limit`() {
        val word = "lorem "
        val huge = word.repeat(1200).trim() // ~7200 chars, no sentence terminators
        val doc = Segmenter(Locale.US, maxSpeakChars = 3800).segment(huge)
        assertTrue("expected multiple chunks", doc.sentences.size >= 2)
        doc.sentences.forEach { s ->
            assertTrue("chunk over limit: ${s.text.length}", s.text.length <= 3800)
            assertEquals(s.text, huge.substring(s.start, s.end)) // offsets still exact
        }
    }

    @Test
    fun `detects paragraph breaks on blank lines`() {
        val doc = segmenter.segment("First para. Still first.\n\nSecond para begins.")
        assertEquals(3, doc.sentences.size)
        assertEquals(false, doc.sentences[0].endsParagraph)
        assertEquals(true, doc.sentences[1].endsParagraph)
        assertEquals(true, doc.sentences[2].endsParagraph) // last sentence always ends its paragraph
    }

    @Test
    fun `empty and whitespace input yields empty document`() {
        assertTrue(segmenter.segment("").isEmpty)
        assertTrue(segmenter.segment("  \n\n  ").isEmpty)
    }

    @Test
    fun `cadence pauses scale with rate and paragraph breaks`() {
        val cadence = ReadingCadence()
        val mid = Sentence(0, "x", 0, 1, endsParagraph = false)
        val para = Sentence(1, "y", 2, 3, endsParagraph = true)
        assertTrue(cadence.pauseAfter(para, 1.0f) > cadence.pauseAfter(mid, 1.0f))
        assertTrue(cadence.pauseAfter(mid, 2.0f) < cadence.pauseAfter(mid, 1.0f))
    }

    @Test
    fun `scaled cadence multiplies both pauses`() {
        val base = ReadingCadence(interSentencePauseMs = 200, paragraphPauseMs = 600)
        assertEquals(ReadingCadence(100, 300), base.scaled(0.5f))
        assertEquals(ReadingCadence(350, 1050), base.scaled(1.75f))
        assertEquals(base, base.scaled(1.0f))
    }

    // ── Romance languages (D-054) ───────────────────────────────────────────────

    private fun sentences(text: String, locale: Locale) = Segmenter(locale).segment(text).sentences.map { it.text }

    @Test
    fun `spanish titles and references do not split`() {
        assertEquals(
            listOf("El Sr. García y la Dra. López llegaron en el s. XIX, según la pág. 12.", "¿Qué pasó después?", "¡Nada!"),
            sentences("El Sr. García y la Dra. López llegaron en el s. XIX, según la pág. 12. ¿Qué pasó después? ¡Nada!", Locale("es", "ES")),
        )
    }

    @Test
    fun `french italian portuguese romanian titles do not split`() {
        assertEquals(listOf("M. Dupont et Mme. Bovary sont là.", "Oui."), sentences("M. Dupont et Mme. Bovary sont là. Oui.", Locale.FRANCE))
        assertEquals(listOf("Il Sig. Rossi e la Dott.ssa Bianchi.", "Va bene."), sentences("Il Sig. Rossi e la Dott.ssa Bianchi. Va bene.", Locale.ITALY))
        assertEquals(listOf("O Sr. Silva e a Sra. Costa, cap. IV.", "Fim."), sentences("O Sr. Silva e a Sra. Costa, cap. IV. Fim.", Locale("pt", "BR")))
        assertEquals(listOf("Dl. Popescu a venit.", "Bine."), sentences("Dl. Popescu a venit. Bine.", Locale("ro", "RO")))
        assertEquals(listOf("«Sr. Puig», va dir.", "Adéu."), sentences("«Sr. Puig», va dir. Adéu.", Locale("ca", "ES")))
    }

    @Test
    fun `english-only mode reproduces the old numbering`() {
        val old = Segmenter(Locale("es", "ES"), oldRules = true).segment("La Sra. García llegó. Bien.")
        assertEquals(3, old.sentences.size)
    }

    @Test
    fun `french guillemets with spaces close their own sentence`() {
        // (The JVM breaker splits less than Android's ICU; these are cases it does split.)
        assertEquals(listOf("« Que vais-je faire ? » se demanda-t-il."), sentences("« Que vais-je faire ? » se demanda-t-il.", Locale.FRANCE))
        assertEquals(listOf("\"Où ? \" dit-il.", "Il partit."), sentences("\"Où ? \" dit-il. Il partit.", Locale.FRANCE))
        assertEquals(listOf("“What?” he said.", "“Nothing.”", "She left."), sentences("“What?” he said. “Nothing.” She left.", Locale.US))
    }

    @Test
    fun `spanish and portuguese dialogue tags stay with the question`() {
        assertEquals(
            listOf("—¿Qué vas a hacer? —preguntó el padre.", "—Nada."),
            sentences("—¿Qué vas a hacer? —preguntó el padre. —Nada.", Locale("es", "ES")),
        )
        assertEquals(listOf("— Onde estás? — perguntou ela."), sentences("— Onde estás? — perguntou ela.", Locale("pt", "PT")))
    }

    @Test
    fun `a question at a verse line end stays its own line`() {
        assertEquals(listOf("¿Quién lo sabe?", "no yo, ni tú."), sentences("¿Quién lo sabe?\nno yo, ni tú.", Locale("es", "ES")))
        assertEquals(listOf("¿Quién lo sabe? no yo."), sentences("¿Quién lo sabe? no yo.", Locale("es", "ES")))
        val doc = Segmenter(Locale.FRANCE).segment("« Quoi ? » dit-il.")
        doc.sentences.forEach { assertEquals(it.text, doc.rawText.substring(it.start, it.end)) }
    }
}
