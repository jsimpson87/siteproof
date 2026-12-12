package app.siteproof.ui.format

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationLabelsTest {

    @Test
    fun clock_formatsMinutesAndSeconds() {
        assertEquals("0:00", DurationLabels.clock(0))
        assertEquals("0:00", DurationLabels.clock(-5))
        assertEquals("0:42", DurationLabels.clock(42_999))
        assertEquals("1:05", DurationLabels.clock(65_000))
        assertEquals("12:30", DurationLabels.clock(750_000))
        assertEquals("1:02:03", DurationLabels.clock(3_723_000))
    }

    @Test
    fun minutesAndSeconds_roundsToTheNearestSecond_neverZero() {
        assertEquals(0 to 42, DurationLabels.minutesAndSeconds(42_300))
        assertEquals(1 to 5, DurationLabels.minutesAndSeconds(64_600))
        assertEquals(0 to 1, DurationLabels.minutesAndSeconds(200))
    }
}
