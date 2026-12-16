package app.lector.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoicePresetsTest {

    private fun preset(name: String, rate: Float = 1f) = VoicePreset(
        name = name, voiceId = "en-us-x-sfg|en-US", voiceLabel = "English (United States) — high quality",
        pauses = PauseLength.LONG, speechRate = rate, pitch = 0.9f, engine = "com.google.android.tts", engineLabel = "Speech Services",
    )

    @Test
    fun `presets survive a save and load, odd characters included`() {
        val list = listOf(
            preset("Night\treading \\ slow", 0.8f),
            preset("Fast", 2.5f).copy(voiceId = null, voiceLabel = "Default (system)", engine = null, engineLabel = null),
        )
        val decoded = VoicePresets.decode(VoicePresets.encode(list))
        // Names are cleaned (a tab is whitespace) and sorted.
        assertEquals(listOf("Fast", "Night reading \\ slow"), decoded.map { it.name })
        assertEquals(list[1], decoded[0])
        assertEquals(list[0].copy(name = "Night reading \\ slow"), decoded[1])
    }

    @Test
    fun `nothing saved, wrong version or broken lines give what can be read`() {
        assertEquals(emptyList<VoicePreset>(), VoicePresets.decode(null))
        assertEquals(emptyList<VoicePreset>(), VoicePresets.decode("9\nx"))
        val good = VoicePresets.encode(listOf(preset("Good")))
        val stored = good + "\nshort\tline\n\t\t\t\t\t\t\t\n" + "Bad numbers\t\tVoice\tPURPLE\tfast\tNaN\t\t"
        val decoded = VoicePresets.decode(stored)
        assertEquals(listOf("Bad numbers", "Good"), decoded.map { it.name })
        val bad = decoded[0]
        assertEquals(PauseLength.NORMAL, bad.pauses)
        assertEquals(1f, bad.speechRate)
        assertEquals(1f, bad.pitch)
        assertNull(bad.voiceId)
    }

    @Test
    fun `rates are clamped to Android's range`() {
        val decoded = VoicePresets.decode(VoicePresets.encode(listOf(preset("A", 40f), preset("B", 0f))))
        assertEquals(listOf(6f, 0.1f), decoded.map { it.speechRate })
    }

    @Test
    fun `saving a name again replaces it, ignoring case`() {
        val list = VoicePresets.upsert(VoicePresets.upsert(emptyList(), preset("Calm")), preset("b"))
        val replaced = VoicePresets.upsert(list, preset("CALM", 1.5f))
        assertEquals(listOf("b", "CALM"), replaced.map { it.name })
        assertEquals(1.5f, VoicePresets.find(replaced, " calm ")!!.speechRate)
        assertEquals(listOf("CALM"), VoicePresets.remove(replaced, "B").map { it.name })
    }

    @Test
    fun `names are trimmed, collapsed and length-limited`() {
        assertEquals("My voice", VoicePresets.cleanName("  My \n  voice "))
        assertEquals(VoicePresets.MAX_NAME, VoicePresets.cleanName("x".repeat(100)).length)
        assertEquals("", VoicePresets.cleanName("   "))
    }

    @Test
    fun `tuning labels`() {
        assertEquals("1.0×", VoicePresets.formatTuning(1f))
        assertEquals("1.25×", VoicePresets.formatTuning(1.25f))
        assertEquals("0.8×", VoicePresets.formatTuning(0.8f))
    }
}
