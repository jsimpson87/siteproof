package app.siteproof.ui.format

import java.util.Locale

/** Clock-style lengths for recordings (pure, unit-tested). */
object DurationLabels {
    /** "0:00", "0:42", "1:05", "12:30", "1:02:03". Rounds down to whole seconds; negatives count as 0. */
    fun clock(ms: Long): String {
        val total = (ms.coerceAtLeast(0L) / 1000L)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%d:%02d", m, s)
    }

    /** Whole minutes and seconds, for spoken labels ("1 minute 5 seconds"). Rounds to the nearest second, at least 1. */
    fun minutesAndSeconds(ms: Long): Pair<Int, Int> {
        val total = ((ms.coerceAtLeast(0L) + 500L) / 1000L).coerceAtLeast(1L).toInt()
        return total / 60 to total % 60
    }
}
