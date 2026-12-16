package app.lector.io

import android.content.Context
import app.lector.core.Emphasis
import app.lector.core.EmphasisMarks
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.InputStream
import java.util.IdentityHashMap

/**
 * PDF text extraction via PdfBox-Android (Apache-2.0). Extracts the text layer;
 * scanned/image-only PDFs yield little or nothing (OCR is a future feature).
 *
 * PdfBox needs a one-time resource init with a Context for its font handling.
 */
class PdfExtractor(context: Context) {

    init {
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    /**
     * Text of the whole document, with bold and italic (from each glyph's font) as
     * [EmphasisMarks]. Underline and strikethrough are drawn lines in a PDF, not text
     * attributes, so they can't be recovered. [onPage] is called as each page starts (1-based
     * page, page count): a long book takes about a minute, so the UI shows the page. An
     * exception thrown from [onPage] (e.g. cancellation) aborts the extraction.
     */
    fun extract(input: InputStream, onPage: (page: Int, pages: Int) -> Unit = { _, _ -> }): String =
        PDDocument.load(input).use { doc ->
            val pages = doc.numberOfPages
            val stripper = EmphasisStripper { page -> onPage(page, pages) }
            stripper.sortByPosition = true
            EmphasisMarks.tidy(stripper.getText(doc)).trim()
        }
}

/**
 * Writes a marker whenever the font's bold/italic state changes between glyphs. Text from the
 * PDF is sanitized as it is written, so only these markers reach the output.
 */
private class EmphasisStripper(private val onPageStart: (Int) -> Unit) : PDFTextStripper() {

    private var current = PLAIN
    private val styles = IdentityHashMap<PDFont, Int>()

    override fun startPage(page: PDPage?) {
        super.startPage(page)
        onPageStart(currentPageNo)
    }

    override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
        val masks = IntArray(textPositions.size) { styleOf(textPositions[it].font) }
        if (masks.isEmpty() || masks.all { it == masks[0] }) {
            switchTo(masks.firstOrNull() ?: current)
            super.writeString(EmphasisMarks.sanitize(text))
            return
        }
        // Mixed styles in one word: split by glyph when the glyphs spell the text exactly
        // (no ligature expansion or reordering); otherwise the word takes its majority style.
        val glyphs = textPositions.joinToString("") { it.unicode.orEmpty() }
        if (glyphs != text) {
            switchTo(masks.groupBy { it }.maxBy { it.value.size }.key)
            super.writeString(EmphasisMarks.sanitize(text))
            return
        }
        textPositions.forEachIndexed { i, p ->
            switchTo(masks[i])
            super.writeString(EmphasisMarks.sanitize(p.unicode.orEmpty()))
        }
    }

    private fun switchTo(mask: Int) {
        if (mask == current) return
        for ((bit, e) in BITS) {
            val was = current and bit != 0
            val now = mask and bit != 0
            if (was != now) super.writeString((if (now) EmphasisMarks.open(e) else EmphasisMarks.close(e)).toString())
        }
        current = mask
    }

    private fun styleOf(font: PDFont?): Int {
        font ?: return PLAIN
        return styles.getOrPut(font) {
            val name = runCatching { font.name }.getOrNull().orEmpty().substringAfter('+').lowercase()
            val d = runCatching { font.fontDescriptor }.getOrNull()
            val bold = (d?.isForceBold == true) || (d?.fontWeight ?: 0f) >= 600f ||
                "bold" in name || "black" in name || "heavy" in name
            val italic = (d?.isItalic == true) || "italic" in name || "oblique" in name
            (if (bold) BOLD else PLAIN) or (if (italic) ITALIC else PLAIN)
        }
    }

    private companion object {
        const val PLAIN = 0
        const val BOLD = 1
        const val ITALIC = 2
        val BITS = listOf(BOLD to Emphasis.BOLD, ITALIC to Emphasis.ITALIC)
    }
}
