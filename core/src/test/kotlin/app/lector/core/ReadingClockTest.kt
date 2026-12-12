package app.lector.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingClockTest {

    @Test
    fun `a new session starts at zero and stands still`() {
        val clock = ReadingClock()
        assertFalse(clock.isRunning)
        assertEquals(0, clock.elapsedAt(123_456))
        assertEquals("00:00", ReadingClock.format(clock.elapsedAt(123_456)))
    }

    @Test
    fun `counts only while reading and keeps the total across pauses`() {
        var clock = ReadingClock().runningIf(true, now = 1_000)
        assertTrue(clock.isRunning)
        assertEquals(4_000, clock.elapsedAt(5_000))

        clock = clock.runningIf(false, now = 6_000) // paused after 5 s
        assertFalse(clock.isRunning)
        assertEquals(5_000, clock.elapsedAt(60_000)) // time paused is not counted

        clock = clock.runningIf(true, now = 100_000)
        assertEquals(7_500, clock.elapsedAt(102_500))
        assertEquals(7_500, clock.runningIf(false, now = 102_500).elapsedAt(999_999))
    }

    @Test
    fun `repeating the current state changes nothing`() {
        val running = ReadingClock().runningIf(true, now = 1_000)
        assertSame(running, running.runningIf(true, now = 9_000)) // start time not moved
        val paused = running.runningIf(false, now = 2_000)
        assertSame(paused, paused.runningIf(false, now = 9_000))
    }

    @Test
    fun `a clock reading earlier than the start never counts backwards`() {
        assertEquals(0, ReadingClock().runningIf(true, now = 5_000).elapsedAt(4_000))
    }

    @Test
    fun `format grows with the time read`() {
        assertEquals("00:00", ReadingClock.format(0))
        assertEquals("00:00", ReadingClock.format(999)) // whole seconds, rounded down
        assertEquals("00:07", ReadingClock.format(7_000))
        assertEquals("05:07", ReadingClock.format((5 * 60 + 7) * 1000L))
        assertEquals("59:59", ReadingClock.format((59 * 60 + 59) * 1000L))
        assertEquals("1:00:00", ReadingClock.format(3_600_000))
        assertEquals("12:03:09", ReadingClock.format(((12 * 60 + 3) * 60 + 9) * 1000L))
        assertEquals("23:59:59", ReadingClock.format(86_399_000))
        assertEquals("1d 00:00:00", ReadingClock.format(86_400_000))
        assertEquals("2d 03:04:05", ReadingClock.format((((2 * 24 + 3) * 60 + 4) * 60 + 5) * 1000L))
        assertEquals("00:00", ReadingClock.format(-5_000))
    }

    @Test
    fun `describe reads naturally`() {
        assertEquals("0 seconds", ReadingClock.describe(0))
        assertEquals("1 second", ReadingClock.describe(1_000))
        assertEquals("2 minutes 5 seconds", ReadingClock.describe(125_000))
        assertEquals("1 hour", ReadingClock.describe(3_600_000))
        assertEquals("1 day 1 minute", ReadingClock.describe(86_460_000))
    }
}
