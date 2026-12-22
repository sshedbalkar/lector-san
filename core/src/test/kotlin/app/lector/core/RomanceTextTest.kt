package app.lector.core

import java.text.Normalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** French, Spanish, Portuguese, Italian, Romanian, Catalan text through every format (D-054). */
class RomanceTextTest {

    private val samples = mapOf(
        "fr" to "Ça m’a coûté cher : où est l’hôtel ? Noël, garçon, cœur, maïs, à bientôt.",
        "fr2" to "Été, forêt, élève, naïve, Noël, garçon, à côté.",
        "es" to "¿Dónde está el niño? ¡Qué pequeño! Año, corazón, pingüino, señorita.",
        "pt" to "Não sei se você está aí; a canção, o avô e a avó, pães e corações.",
        "it" to "Perché è così? Città, virtù, più, caffè, però, ventitré.",
        "ca" to "L’àvia i el noi van a la plaça; col·lecció, perquè, què, això.",
        "ro" to "Știință, țară, școală, ăsta, înțelege, mâine și încă.",
    )

    @Test
    fun `utf-8 text in every format keeps every letter`() {
        for ((lang, text) in samples) {
            assertEquals(lang, text, TextExtractor.extract("a.txt", text.toByteArray()))
            assertEquals(lang, text, TextExtractor.extract("a.md", text.toByteArray()))
            assertEquals(lang, text, TextExtractor.htmlToText("<p>$text</p>"))
        }
    }

    @Test
    fun `latin-1 and windows-1252 files decode`() {
        for (lang in listOf("fr2", "es", "pt", "it", "ca")) {
            val text = samples.getValue(lang).replace('’', '\'')
            assertEquals(lang, text, TextExtractor.extract("a.txt", text.toByteArray(Charsets.ISO_8859_1)))
        }
        val cp1252 = "L’été « déjà » — œuvre"
        assertEquals(cp1252, TextExtractor.extract("a.txt", cp1252.toByteArray(charset("windows-1252"))))
    }

    @Test
    fun `romanian windows-1250 files decode`() {
        val text = "Şcoala şi ţara: învăţătorul aşteaptă, fără îndoială, până mâine."
        assertEquals(text, TextExtractor.extract("a.txt", text.toByteArray(charset("windows-1250"))))
    }

    @Test
    fun `html declared charset is used for non-utf-8 bytes`() {
        val html = "<html><head><meta charset=\"iso-8859-2\"></head><body><p>Şi ţară.</p></body></html>"
        assertEquals("Şi ţară.", TextExtractor.extract("a.html", html.toByteArray(charset("ISO-8859-2"))))
    }

    @Test
    fun `a stray byte does not turn a utf-8 book into mojibake`() {
        val bytes = "Café crème, déjà vu, à la carte. ".repeat(20).toByteArray() + byteArrayOf(0xE9.toByte())
        assertTrue(TextExtractor.extract("a.txt", bytes).startsWith("Café crème"))
    }

    @Test
    fun `named entities for every romance accent decode`() {
        val html = "<p>&Agrave;&aacute;&acirc;&atilde;&ccedil;&eacute;&ecirc;&iacute;&iuml;&ntilde;&oacute;" +
            "&ocirc;&otilde;&uacute;&uuml;&ugrave;&oelig;&iquest;&iexcl;&ordf;&ordm;&euro;&laquo;&raquo;&bdquo;</p>"
        assertEquals("Àáâãçéêíïñóôõúüùœ¿¡ªº€«»„", TextExtractor.htmlToText(html))
    }

    @Test
    fun `decomposed accents are composed`() {
        val nfd = Normalizer.normalize("Él está aquí; ça, João.", Normalizer.Form.NFD)
        assertEquals("Él está aquí; ça, João.", TextExtractor.extract("a.txt", nfd.toByteArray()))
    }

    @Test
    fun `french no-break spaces before punctuation stay no-break`() {
        assertEquals("Quoi\u202F? Oui\u00A0!", TextExtractor.normalizeSpaces("Quoi\u202F? Oui\u00A0!"))
    }

    // ── RTF: escapes used to be dropped ("caf\'e9" → "caf") ─────────────────────

    private fun rtf(body: String, header: String = """{\rtf1\ansi\ansicpg1252\deff0{\fonttbl{\f0 Times New Roman;}}{\colortbl;\red0\green0\blue0;}""") =
        TextExtractor.extract("a.rtf", "$header$body}".toByteArray(Charsets.ISO_8859_1))

    @Test
    fun `rtf hex escapes decode in the document code page`() {
        assertEquals("Café, señor, coração, città.", rtf("""\f0 Caf\'e9, se\'f1or, cora\'e7\'e3o, citt\'e0.\par"""))
    }

    @Test
    fun `rtf unicode escapes decode and skip their fallback`() {
        assertEquals("Știință și țară", rtf("""\uc1\u536?tiin\u539?\u259? \u537?i \u539?ar\u259?"""))
        assertEquals("ăâ", rtf("""\uc2\u259\'3f\'3f\u226 ??"""))
        assertEquals("€", rtf("""\u8364?"""))
    }

    @Test
    fun `rtf windows-1250 code page`() {
        val header = """{\rtf1\ansi\ansicpg1250\deff0"""
        assertEquals("Şi ţară", rtf("""\'aai \'fear\'e3""", header))
    }

    @Test
    fun `rtf header groups are not read`() {
        val out = rtf("""{\*\generator Riched20;}{\info{\title Secret}{\author Someone}}Bonjour.\par""")
        assertEquals("Bonjour.", out)
        assertFalse(out, out.contains("Times"))
    }

    @Test
    fun `rtf escaped characters`() {
        assertEquals("a\\b {c} d\u00A0e f-g hi", rtf("""a\\b \{c\} d\~e f\_g h\-i"""))
    }

    @Test
    fun `rtf footnotes and fields are not read mid-sentence`() {
        assertEquals("Texto aquí seguido.", rtf("""Texto aquí{\footnote Nota al pie.} seguido.""".replace("í", "\\'ed")))
        assertEquals("Ver enlace.", rtf("""Ver {\field{\*\fldinst HYPERLINK "http://x"}{\fldrslt enlace}}."""))
    }

    @Test(timeout = 3000)
    fun `a large rtf decodes quickly`() {
        rtf("""Caf\'e9 \u233? """.repeat(100_000) + "{".repeat(10_000))
    }
}
