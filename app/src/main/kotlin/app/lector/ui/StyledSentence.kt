package app.lector.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import app.lector.core.Emphasis
import app.lector.core.EmphasisSpan

/**
 * [text] with the document's emphasis: bold as [bold] weight, italic, underline,
 * strikethrough (both lines where they overlap). [spans] are relative to [text]; out-of-range
 * parts are clipped. The reader measures pages with this same string, so pages still fit.
 */
internal fun styledSentence(
    text: String,
    spans: List<EmphasisSpan>,
    bold: FontWeight = FontWeight.Bold,
): AnnotatedString {
    if (spans.isEmpty()) return AnnotatedString(text)
    val builder = AnnotatedString.Builder(text)
    val decorated = ArrayList<EmphasisSpan>()
    for (span in spans) {
        val start = span.start.coerceIn(0, text.length)
        val end = span.end.coerceIn(start, text.length)
        if (start == end) continue
        when (span.emphasis) {
            Emphasis.BOLD -> builder.addStyle(SpanStyle(fontWeight = bold), start, end)
            Emphasis.ITALIC -> builder.addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
            Emphasis.UNDERLINE, Emphasis.STRIKETHROUGH -> decorated.add(EmphasisSpan(start, end, span.emphasis))
        }
    }
    // A later SpanStyle's decoration replaces an earlier one, so combine them per segment.
    if (decorated.isNotEmpty()) {
        val cuts = decorated.flatMap { listOf(it.start, it.end) }.distinct().sorted()
        for (k in 0 until cuts.lastIndex) {
            val from = cuts[k]
            val to = cuts[k + 1]
            val on = decorated.filter { it.start <= from && it.end >= to }.map { it.emphasis }.toSet()
            val lines = buildList {
                if (Emphasis.UNDERLINE in on) add(TextDecoration.Underline)
                if (Emphasis.STRIKETHROUGH in on) add(TextDecoration.LineThrough)
            }
            if (lines.isNotEmpty()) builder.addStyle(SpanStyle(textDecoration = TextDecoration.combine(lines)), from, to)
        }
    }
    return builder.toAnnotatedString()
}
