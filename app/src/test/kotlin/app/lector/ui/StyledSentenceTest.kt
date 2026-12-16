package app.lector.ui

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import app.lector.core.Emphasis
import app.lector.core.EmphasisSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StyledSentenceTest {

    @Test
    fun `no emphasis gives the plain text`() {
        val s = styledSentence("Plain.", emptyList())
        assertEquals("Plain.", s.text)
        assertTrue(s.spanStyles.isEmpty())
    }

    @Test
    fun `bold, italic and both decorations where they overlap`() {
        val text = "bold it under both struck"
        fun span(word: String, e: Emphasis, to: String = word) =
            EmphasisSpan(text.indexOf(word), text.indexOf(to) + to.length, e)
        val s = styledSentence(
            text,
            listOf(
                span("bold", Emphasis.BOLD), span("it", Emphasis.ITALIC),
                span("under", Emphasis.UNDERLINE, to = "both"), span("both", Emphasis.STRIKETHROUGH, to = "struck"),
                EmphasisSpan(19, 99, Emphasis.BOLD), // "struck", clipped to the text
            ),
        )
        val styles = s.spanStyles.map { s.text.substring(it.start, it.end) to it.item }
        assertTrue(styles.any { it.first == "bold" && it.second.fontWeight == FontWeight.Bold })
        assertTrue(styles.any { it.first == "it" && it.second.fontStyle == FontStyle.Italic })
        fun decoration(part: String) = styles.single { it.first == part }.second.textDecoration
        assertEquals(TextDecoration.Underline, decoration("under "))
        assertEquals(TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough)), decoration("both"))
        assertEquals(TextDecoration.LineThrough, decoration(" struck"))
        assertTrue(styles.any { it.first == "struck" && it.second.fontWeight == FontWeight.Bold })
    }
}
