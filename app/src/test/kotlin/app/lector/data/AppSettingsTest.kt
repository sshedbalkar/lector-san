package app.lector.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AppSettingsTest {

    @Test
    fun `nothing saved gives the defaults`() {
        val s = AppSettings.decode { null }
        assertEquals(AppSettings(), s)
        assertEquals(ThemeMode.SYSTEM, s.theme)
        assertEquals(false, s.privacyMode)
        assertEquals(true, s.lockScreenPlayer)
        assertEquals(true, s.keepScreenOn)
    }

    @Test
    fun `every setting survives a save and load`() {
        val custom = AppSettings(
            theme = ThemeMode.DARK,
            textSize = TextSize.EXTRA_LARGE,
            pauses = PauseLength.LONG,
            privacyMode = true,
            lockScreenPlayer = false,
            keepScreenOn = false,
        )
        val saved = custom.encode()
        assertEquals(AppSettings.KEYS.toSet(), saved.keys)
        assertEquals(custom, AppSettings.decode(saved::get))
    }

    @Test
    fun `unknown or corrupt values fall back to defaults, one by one`() {
        val stored = mapOf(
            AppSettings.KEY_THEME to "PURPLE",
            AppSettings.KEY_TEXT_SIZE to "LARGE",
            AppSettings.KEY_PRIVACY to "yes",
            AppSettings.KEY_KEEP_SCREEN_ON to "false",
        )
        val s = AppSettings.decode(stored::get)
        assertEquals(ThemeMode.SYSTEM, s.theme)       // unknown → default
        assertEquals(TextSize.LARGE, s.textSize)      // valid → kept
        assertEquals(false, s.privacyMode)            // not a strict boolean → default
        assertEquals(false, s.keepScreenOn)           // valid → kept
        assertEquals(PauseLength.NORMAL, s.pauses)    // missing → default
    }

    @Test
    fun `default text size and pauses match the original reader`() {
        assertEquals(19f, TextSize.DEFAULT.fontSp)
        assertEquals(32f, TextSize.DEFAULT.lineHeightSp)
        assertEquals(1.0f, PauseLength.NORMAL.factor)
    }

    @Test
    fun `preset rate and pitch survive, follow-Android and junk read as null`() {
        val custom = AppSettings(speechRate = 1.25f, pitch = 0.9f)
        assertEquals(custom, AppSettings.decode(custom.encode()::get))
        assertEquals("system", AppSettings().encode()[AppSettings.KEY_SPEECH_RATE])
        val junk = mapOf(AppSettings.KEY_SPEECH_RATE to "fast", AppSettings.KEY_PITCH to "NaN")
        assertEquals(AppSettings(), AppSettings.decode(junk::get))
        assertEquals(6f, AppSettings.decode(mapOf(AppSettings.KEY_SPEECH_RATE to "99")::get).speechRate)
    }
}
