package app.lector.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hard-wrapped lines joined, intentional line breaks (verse, lists, headings) kept (D-053). */
class LineUnwrapTest {

    private val p1 = "It was the best of times, it was the worst of times, it was the age of wisdom, " +
        "it was the age of foolishness, it was the epoch of belief, it was the epoch of incredulity, " +
        "it was the season of Light, it was the season of Darkness."
    private val p2 = "There were a king with a large jaw and a queen with a plain face, on the throne of " +
        "England; there were a king with a large jaw and a queen with a fair face, on the throne of France."
    private val p3 = "In both countries it was clearer than crystal to the lords of the State preserves " +
        "of loaves and fishes, that things in general were settled for ever."

    /** Greedy wrap at [width] columns, as a plain-text book or an email client does. */
    private fun wrap(paragraph: String, width: Int = 70): String {
        val lines = mutableListOf<String>()
        var line = StringBuilder()
        for (word in paragraph.split(' ')) {
            if (line.isNotEmpty() && line.length + 1 + word.length > width) {
                lines += line.toString()
                line = StringBuilder()
            }
            if (line.isNotEmpty()) line.append(' ')
            line.append(word)
        }
        lines += line.toString()
        return lines.joinToString("\n")
    }

    private val poem = """
        Whose woods these are I think I know.
        His house is in the village though;
        He will not see me stopping here
        To watch his woods fill up with snow.
    """.trimIndent()

    @Test
    fun `wrapped paragraphs become one line each`() {
        val text = listOf(p1, p2, p3).joinToString("\n\n") { wrap(it) }
        assertEquals("$p1\n\n$p2\n\n$p3", LineUnwrap.unwrap(text))
    }

    @Test
    fun `a poem inside a wrapped book keeps its lines`() {
        val text = listOf(wrap(p1), poem, wrap(p2), wrap(p3)).joinToString("\n\n")
        assertEquals("$p1\n\n$poem\n\n$p2\n\n$p3", LineUnwrap.unwrap(text))
    }

    @Test
    fun `a document of verse alone is unchanged`() {
        val verse = List(4) { poem }.joinToString("\n\n")
        assertEquals(verse, LineUnwrap.unwrap(verse))
    }

    @Test
    fun `long verse lines with capitals are kept even in a wrapped book`() {
        val longVerse = """
            Of Man's first disobedience, and the fruit of that forbidden tree whose
            Mortal taste brought death into the World, and all our woe, with loss
            Of Eden, till one greater Man restore us, and regain the blissful seat,
            Sing, Heavenly Muse, that, on the secret top of Oreb, or of Sinai, didst
        """.trimIndent()
        val text = listOf(wrap(p1), longVerse, wrap(p2), wrap(p3)).joinToString("\n\n")
        assertTrue(LineUnwrap.unwrap(text).contains(longVerse))
    }

    @Test
    fun `one paragraph per line is not touched`() {
        val text = listOf(p1, p2, p3, p1, p2).joinToString("\n")
        assertEquals(text, LineUnwrap.unwrap(text))
    }

    @Test
    fun `a list of short sentences one per line is not touched`() {
        val text = List(12) { "Sentence number $it is a complete thought that ends right here." }.joinToString("\n")
        assertEquals(text, LineUnwrap.unwrap(text))
    }

    @Test
    fun `list items, lone page numbers and all-caps headings keep their line`() {
        val text = wrap(p1) + "\n" + "CHAPTER ONE" + "\n" + wrap(p2) + "\n" + "12" + "\n" + wrap(p3) +
            "\n- first item of the list\n- second item"
        val out = LineUnwrap.unwrap(text)
        assertTrue(out, out.contains("\nCHAPTER ONE\n"))
        assertTrue(out, out.contains("\n12\n"))
        assertTrue(out, out.contains("\n- first item of the list\n- second item"))
        assertTrue(out, out.startsWith(p1))
    }

    @Test
    fun `pdf text without blank lines keeps short paragraph ends`() {
        val text = listOf(p1, p2, p3, p1, p2, p3).joinToString("\n") { wrap(it) }
        assertEquals(listOf(p1, p2, p3, p1, p2, p3).joinToString("\n"), LineUnwrap.unwrap(text))
    }

    @Test
    fun `a word hyphenated across lines is rejoined`() {
        val text = wrap(p1) + "\n\n" + wrap(p2) + "\n\nIn both countries it was clearer than crystal to the lords of the exam-\n" +
            "ple preserves of loaves and fishes, that things in general were settled.\n\n" + wrap(p3) +
            "\n\nFor example."
        val out = LineUnwrap.unwrap(text)
        assertTrue(out, out.contains("the example preserves"))
    }

    @Test
    fun `a compound broken at its hyphen keeps it`() {
        val fr = "Il était une fois, dans un pays lointain, un vieux meunier qui dit-il peut-\n" +
            "être avait trois fils et un moulin au bord de la rivière tranquille, et puis\n" +
            "le plus jeune des fils, qui s'appelait Jean, ne reçut qu'un chat pour tout\n" +
            "héritage, ce qui le rendit fort triste et pensif pendant de longues journées."
        val out = LineUnwrap.unwrap(fr)
        assertTrue(out, out.contains("peut-être avait"))
        assertFalse(out, out.contains("\n"))
    }

    @Test
    fun `spanish and french dialogue turns keep their line`() {
        val es = "Entonces el viejo se levantó despacio de la silla, miró por la ventana y le\n" +
            "dijo a su hijo con una voz muy cansada y triste lo que tenía que decirle:\n" +
            "—¿Qué vas a hacer ahora con tu vida, hijo mío, si ya no tienes el molino?\n" +
            "— Bonjour, dit-il, en entrant dans la grande salle où tout le monde dormait."
        val out = LineUnwrap.unwrap(es)
        assertTrue(out, out.contains("decirle:\n—¿Qué"))
        assertTrue(out, out.contains("molino?\n— Bonjour"))
        assertTrue(out, out.contains("y le dijo"))
    }

    @Test
    fun `indented lines start a new line`() {
        val text = wrap(p1) + "\n    " + wrap(p2).replace("\n", "\n ") + "\n\n" + wrap(p3)
        val out = LineUnwrap.unwrap(text)
        assertTrue(out, out.startsWith("$p1\n    There"))
    }

    @Test
    fun `emphasis markers are kept and not counted`() {
        val b = EmphasisMarks.open(Emphasis.BOLD)
        val e = EmphasisMarks.close(Emphasis.BOLD)
        val marked = wrap(p1).replaceFirst("worst", "${b}worst$e") + "\n\n" + wrap(p2) + "\n\n" + wrap(p3)
        val out = LineUnwrap.unwrap(marked)
        assertEquals("$p1\n\n$p2\n\n$p3", EmphasisMarks.strip(out))
        assertTrue(out.contains("${b}worst$e"))
    }

    @Test
    fun `wrapped chinese is joined without a space`() {
        val line = "这是一个很长的句子用来测试中文文本在换行时不应该插入空格因为中文不使用空格分隔词语这里继续写一些"
        val text = List(6) { line }.joinToString("\n")
        assertEquals(List(6) { line }.joinToString(""), LineUnwrap.unwrap(text))
    }

    @Test(timeout = 3000)
    fun `a large wrapped book finishes quickly`() {
        val book = List(20_000) { wrap(listOf(p1, p2, p3)[it % 3]) }.joinToString("\n\n")
        assertFalse(LineUnwrap.unwrap(book).contains("of\nloaves"))
    }
}
