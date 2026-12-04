package app.lector.io

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.InputStream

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
     * Text of the whole document. [onPage] is called as each page starts (1-based page,
     * page count): a long book takes about a minute, so the UI shows the page. An exception
     * thrown from [onPage] (e.g. cancellation) aborts the extraction.
     */
    fun extract(input: InputStream, onPage: (page: Int, pages: Int) -> Unit = { _, _ -> }): String =
        PDDocument.load(input).use { doc ->
            val pages = doc.numberOfPages
            val stripper = object : PDFTextStripper() {
                override fun startPage(page: PDPage?) {
                    super.startPage(page)
                    onPage(currentPageNo, pages)
                }
            }
            stripper.sortByPosition = true
            stripper.getText(doc).trim()
        }
}
