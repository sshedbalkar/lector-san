package app.lector.core

/**
 * Time spent reading aloud in this session: [accumulatedMs] from earlier stretches plus, while
 * running, the time since [runningSince]. Times are from one monotonic clock (on Android,
 * `SystemClock.elapsedRealtime`). Immutable: every change returns a new value, so it can sit in
 * UI state and screens can tick their own display without the clock changing every second.
 */
data class ReadingClock(val accumulatedMs: Long = 0, val runningSince: Long? = null) {

    val isRunning: Boolean get() = runningSince != null

    /** Total reading time at [now]. */
    fun elapsedAt(now: Long): Long = accumulatedMs + (runningSince?.let { (now - it).coerceAtLeast(0) } ?: 0)

    /** Runs while [reading], holds still otherwise. Already in that state → unchanged. */
    fun runningIf(reading: Boolean, now: Long): ReadingClock = when {
        reading && runningSince == null -> copy(runningSince = now)
        !reading && runningSince != null -> ReadingClock(accumulatedMs = elapsedAt(now))
        else -> this
    }

    companion object {
        private const val MINUTE = 60L
        private const val HOUR = 60 * MINUTE
        private const val DAY = 24 * HOUR

        /**
         * Grows with the time read: `00:00`–`59:59`, then `1:00:00`–`23:59:59`, then
         * `1d 00:00:00`. Whole seconds, rounded down.
         */
        fun format(ms: Long): String {
            val s = ms.coerceAtLeast(0) / 1000
            val clock = "%02d:%02d".format(s % HOUR / MINUTE, s % MINUTE)
            return when {
                s < HOUR -> clock
                s < DAY -> "%d:%s".format(s / HOUR, clock)
                else -> "%dd %02d:%s".format(s / DAY, s % DAY / HOUR, clock)
            }
        }

        /** Spoken form for screen readers, e.g. "1 hour 2 minutes 5 seconds"; "0 seconds" at the start. */
        fun describe(ms: Long): String {
            val s = ms.coerceAtLeast(0) / 1000
            val parts = listOf(s / DAY to "day", s % DAY / HOUR to "hour", s % HOUR / MINUTE to "minute", s % MINUTE to "second")
                .filter { it.first > 0 }
                .map { (n, unit) -> "$n $unit" + if (n == 1L) "" else "s" }
            return parts.joinToString(" ").ifEmpty { "0 seconds" }
        }
    }
}
