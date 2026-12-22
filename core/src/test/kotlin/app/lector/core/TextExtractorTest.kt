package app.lector.core

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextExtractorTest {

    @Test
    fun `tabs and odd spaces become plain spaces, length kept`() {
        val text = "Two\troads\u2003diverged\u3000in\u000Ba\u000Cwood,\u00A0and I\n—"
        val out = TextExtractor.normalizeSpaces(text)
        assertEquals("Two roads diverged in a wood,\u00A0and I\n—", out)
        assertEquals(text.length, out.length)
    }

    @Test
    fun `text without odd spaces is returned unchanged`() {
        val text = "Plain line.\nNext line."
        assertTrue(TextExtractor.normalizeSpaces(text) === text)
    }

    @Test(timeout = 3000)
    fun `normalizing a large tab-separated text is linear`() {
        val big = "word\t".repeat(400_000)
        assertEquals("word ".repeat(400_000), TextExtractor.normalizeSpaces(big))
    }

    @Test
    fun `plain text passes through`() {
        val text = "Hello world.\nSecond line."
        assertEquals(text, TextExtractor.extract("note.txt", text.toByteArray()))
    }

    @Test
    fun `supported extensions detected case-insensitively`() {
        assertTrue(TextExtractor.isSupported("Book.EPUB"))
        assertTrue(TextExtractor.isSupported("readme.md"))
        assertTrue(TextExtractor.isSupported("page.HTML"))
        assertTrue(TextExtractor.isSupported("data.csv"))
        assertFalse("PDF handled by the app layer, not core", TextExtractor.isSupported("scan.pdf"))
        assertFalse(TextExtractor.isSupported("archive.zip"))
    }

    @Test
    fun `html file extension is stripped to text`() {
        val text = TextExtractor.extract("page.html", "<p>Hello <b>there</b>.</p>".toByteArray())
        assertEquals("Hello there.", text)
    }

    @Test
    fun `looksLikeText accepts prose and rejects binary`() {
        assertTrue(TextExtractor.looksLikeText("Just some words.\nAnother line.".toByteArray()))
        val binary = ByteArray(64) { if (it % 3 == 0) 0 else 200.toByte() } // contains NULs
        assertFalse(TextExtractor.looksLikeText(binary))
        assertFalse(TextExtractor.looksLikeText(ByteArray(0)))
    }

    @Test
    fun `html source line breaks are spaces, br and p are breaks`() {
        val html = "<p>A sentence the editor\nwrapped in the\r\nmiddle.</p>\n<p>Roses are red,<br>\nViolets are blue.</p>"
        assertEquals("A sentence the editor wrapped in the middle.\n\nRoses are red,\nViolets are blue.", TextExtractor.htmlToText(html))
    }

    @Test
    fun `html pre keeps its lines`() {
        assertEquals(
            "Before.\nline one\nline two\nAfter.",
            TextExtractor.htmlToText("<p>Before.</p><pre>line one\nline two</pre><p>After.</p>").replace("\n\n", "\n"),
        )
    }

    @Test
    fun `old line breaks reproduce the earlier html output`() {
        assertEquals("one\ntwo", TextExtractor.htmlToText("<p>one\ntwo</p>", oldLineBreaks = true))
    }

    @Test
    fun `rtf file line ends are not text, par and line are`() {
        val rtf = "{\\rtf1\\ansi A sentence the writer \r\nwrapped.\\par\r\nRoses are red,\\line Violets are blue.\\par}"
        assertEquals("A sentence the writer wrapped.\nRoses are red,\nViolets are blue.", TextExtractor.extract("note.rtf", rtf.toByteArray()))
    }

    @Test
    fun `windows and old mac line ends become newlines`() {
        assertEquals("a,b\nc,d\ne,f", TextExtractor.extract("t.csv", "a,b\r\nc,d\re,f".toByteArray()))
    }

    @Test
    fun `wrapped markdown joins, structure and hard breaks stay`() {
        val line = "Alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu"
        val md = "# Title\n\n$line xi\nomicron pi rho.\n\n- $line one\n- item two\n\n" +
            "Roses are red,  \nViolets are blue,\\\nSugar is sweet.\n\n$line again\nand the end.\n\n$line more\nand done."
        assertEquals(
            "Title\n\n$line xi omicron pi rho.\n\n$line one\nitem two\n\n" +
                "Roses are red,\nViolets are blue,\nSugar is sweet.\n\n$line again and the end.\n\n$line more and done.",
            TextExtractor.extract("n.md", md.toByteArray()),
        )
    }

    @Test
    fun `rtf control words are stripped`() {
        val rtf = """{\rtf1\ansi\deff0 Hello \b world\b0 .}"""
        val text = TextExtractor.extract("note.rtf", rtf.toByteArray())
        assertTrue(text.contains("Hello"))
        assertTrue(text.contains("world"))
        assertFalse(text.contains("\\rtf"))
    }

    @Test
    fun `html is stripped to readable text with paragraph breaks`() {
        val html = "<html><body><h1>Title</h1><p>First &amp; only.</p>" +
            "<style>.x{color:red}</style><p>Next para.</p></body></html>"
        val text = TextExtractor.htmlToText(html)
        assertTrue(text.contains("Title"))
        assertTrue(text.contains("First & only."))
        assertTrue(text.contains("Next para."))
        assertFalse("style body must be removed", text.contains("color:red"))
        assertFalse("no tags remain", text.contains("<"))
    }

    @Test
    fun `epub is extracted in spine order`() {
        val epub = buildEpub(
            spine = listOf("c2", "c1"), // deliberately not manifest order
            chapters = mapOf(
                "c1" to ("chap1.xhtml" to "<html><body><p>Chapter one body.</p></body></html>"),
                "c2" to ("chap2.xhtml" to "<html><body><p>Chapter two body.</p></body></html>"),
            ),
        )
        val text = TextExtractor.extract("book.epub", epub)
        val idxTwo = text.indexOf("Chapter two body.")
        val idxOne = text.indexOf("Chapter one body.")
        assertTrue("both chapters present", idxOne >= 0 && idxTwo >= 0)
        assertTrue("spine order respected (two before one)", idxTwo < idxOne)
    }

    @Test
    fun `epub resolves hrefs relative to the opf directory`() {
        // OPF lives in OEBPS/, chapter href is relative to it.
        val epub = buildEpub(
            spine = listOf("c1"),
            chapters = mapOf("c1" to ("text/only.xhtml" to "<p>Nested chapter.</p>")),
            opfDir = "OEBPS",
        )
        val text = TextExtractor.extract("book.epub", epub)
        assertTrue(text.contains("Nested chapter."))
    }

    @Test
    fun `epub chapter heading is read once, not again from the page title`() {
        val chapter = """
            <?xml version="1.0" encoding="UTF-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml"><head><title>Chapter One</title>
            <link rel="stylesheet" href="s.css"/></head>
            <body><h1>Chapter One</h1><p>The body.</p></body></html>
        """.trimIndent()
        val epub = buildEpub(spine = listOf("c1"), chapters = mapOf("c1" to ("c1.xhtml" to chapter)))
        val text = TextExtractor.extract("book.epub", epub)
        assertEquals(1, Regex("Chapter One").findAll(text).count())
        assertTrue(text.contains("The body."))
    }

    @Test
    fun `html page title is not read, headings and similar tags are`() {
        val html = "<html><head><title lang=\"en\">Site name | Page</title></head><body>" +
            "<titlepage>Kept text.</titlepage><svg><title>Icon</title></svg><h2>Heading.</h2></body></html>"
        val text = TextExtractor.htmlToText(html)
        assertFalse(text.contains("Site name"))
        assertFalse(text.contains("Icon"))
        assertTrue(text.contains("Kept text."))
        assertTrue(text.contains("Heading."))
    }

    @Test
    fun `an unclosed or oversized title is left alone rather than eating the chapter`() {
        assertTrue(TextExtractor.htmlToText("<title>Never closed<p>Body text.</p>").contains("Body text."))
        val long = "<title>" + "x".repeat(3_000) + "</title><p>After.</p>"
        assertTrue(TextExtractor.htmlToText(long).contains("After."))
    }

    @Test
    fun `epub emphasis is kept per chapter - an unclosed tag ends with its chapter`() {
        val epub = buildEpub(
            spine = listOf("c1", "c2"),
            chapters = mapOf(
                "c1" to ("c1.xhtml" to "<p>One <b>bold never closed.</p>"),
                "c2" to ("c2.xhtml" to "<p>Two <i>italic</i> here.</p>"),
            ),
        )
        val styled = TextExtractor.extractStyled("book.epub", epub)
        assertEquals(TextExtractor.extract("book.epub", epub), styled.text)
        val spans = styled.emphasis.map { styled.text.substring(it.start, it.end) to it.emphasis }
        assertEquals(listOf("bold never closed." to Emphasis.BOLD, "italic" to Emphasis.ITALIC), spans)
    }

    // Builds a minimal valid-enough EPUB zip in memory.
    private fun buildEpub(
        spine: List<String>,
        chapters: Map<String, Pair<String, String>>, // id -> (hrefRelToOpf, xhtml)
        opfDir: String = "",
    ): ByteArray {
        val opfPath = if (opfDir.isEmpty()) "content.opf" else "$opfDir/content.opf"
        val manifest = chapters.entries.joinToString("\n") { (id, hrefDoc) ->
            """<item id="$id" href="${hrefDoc.first}" media-type="application/xhtml+xml"/>"""
        }
        val spineXml = spine.joinToString("\n") { """<itemref idref="$it"/>""" }
        val opf = """
            <?xml version="1.0"?>
            <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
              <manifest>
                $manifest
              </manifest>
              <spine>
                $spineXml
              </spine>
            </package>
        """.trimIndent()
        val container = """
            <?xml version="1.0"?>
            <container xmlns="urn:oasis:names:tc:opendocument:xmlns:container" version="1.0">
              <rootfiles>
                <rootfile full-path="$opfPath" media-type="application/oebps-package+xml"/>
              </rootfiles>
            </container>
        """.trimIndent()

        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", container)
            put(opfPath, opf)
            chapters.values.forEach { (href, xhtml) ->
                val full = if (opfDir.isEmpty()) href else "$opfDir/$href"
                put(full, xhtml)
            }
        }
        return bos.toByteArray()
    }
}
