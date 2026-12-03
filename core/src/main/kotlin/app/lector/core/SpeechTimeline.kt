package app.lector.core

import kotlin.math.roundToLong

/**
 * Estimated listening time, for time-based skipping (±5 s, ±10 s, ±1 min).
 *
 * System TTS exposes no audio timeline, so time is estimated: speech length from the
 * sentence's character count at [charsPerSecond] (1.0× rate), divided by the rate, plus
 * the [cadence] pause that follows it. Playback can only start at a sentence boundary,
 * so a skip lands on the sentence start nearest the target time — and always moves at
 * least one sentence in the requested direction, so every press does something.
 */
class SpeechTimeline(
    private val cadence: ReadingCadence = ReadingCadence(),
    /** Typical TTS speed at 1.0× (~165 words per minute of ~6 chars incl. space). */
    private val charsPerSecond: Double = 15.0,
) {
    /** Estimated time from the start of [sentence] to the start of the next one. */
    fun estimateMs(sentence: Sentence, rate: Float): Long =
        speechMs(sentence.text.length, rate) + cadence.pauseAfter(sentence, rate)

    /**
     * Sentence index to seek to for a skip of [seconds] (negative = back) from sentence
     * [from], [offsetInSentence] characters in (the engine's word position; 0 if unknown).
     */
    fun skip(document: Document, from: Int, offsetInSentence: Int, seconds: Int, rate: Float): Int {
        val sentences = document.sentences
        if (sentences.isEmpty() || seconds == 0) return from.coerceIn(0, maxOf(0, sentences.lastIndex))
        val last = sentences.lastIndex
        val cur = from.coerceIn(0, last)
        val elapsed = speechMs(offsetInSentence.coerceIn(0, sentences[cur].text.length), rate)
        // Target, as milliseconds relative to the start of the current sentence.
        val target = elapsed + seconds * 1000L

        return if (seconds > 0) {
            var start = 0L // start time of sentence i
            var i = cur
            while (i < last && start + estimateMs(sentences[i], rate) <= target) {
                start += estimateMs(sentences[i], rate)
                i++
            }
            if (i < last && target - start > estimateMs(sentences[i], rate) / 2) i++ // nearer the next start
            maxOf(i, minOf(cur + 1, last))
        } else {
            var start = 0L
            var i = cur
            while (i > 0 && start > target) {
                i--
                start -= estimateMs(sentences[i], rate)
            }
            if (start < target && (start + estimateMs(sentences[i], rate)) - target < target - start) i++ // nearer the next start
            // Never forward; and with no progress into the current sentence, go back at least one.
            if (elapsed == 0L) minOf(i, maxOf(cur - 1, 0)) else minOf(i, cur)
        }
    }

    private fun speechMs(chars: Int, rate: Float): Long =
        (chars / charsPerSecond * 1000 / rate.coerceIn(0.5f, 4.0f)).roundToLong()
}
