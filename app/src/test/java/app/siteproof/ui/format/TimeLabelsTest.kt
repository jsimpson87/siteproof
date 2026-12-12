package app.siteproof.ui.format

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class TimeLabelsTest {

    private val zone = ZoneId.of("Europe/London")
    private val uk = Locale.UK
    // Saturday 5 December 2026, 14:00 local.
    private val now = Instant.parse("2026-12-05T14:00:00Z")

    private fun at(iso: String) = Instant.parse(iso)

    @Test
    fun relative_sameDay_isTime() {
        assertEquals(RelativeLabel.Time("08:15"), TimeLabels.relative(at("2026-12-05T08:15:00Z"), now, zone, uk))
    }

    @Test
    fun relative_justAfterLocalMidnight_isToday() {
        assertEquals(RelativeLabel.Time("00:05"), TimeLabels.relative(at("2026-12-05T00:05:00Z"), now, zone, uk))
    }

    @Test
    fun relative_previousDay_isYesterday() {
        assertEquals(RelativeLabel.Yesterday, TimeLabels.relative(at("2026-12-04T23:59:00Z"), now, zone, uk))
    }

    @Test
    fun relative_withinWeek_isWeekday() {
        assertEquals(RelativeLabel.Weekday("Mon"), TimeLabels.relative(at("2026-11-30T10:00:00Z"), now, zone, uk))
    }

    @Test
    fun relative_olderThisYear_isShortDate() {
        assertEquals(RelativeLabel.Date("28 Nov"), TimeLabels.relative(at("2026-11-28T10:00:00Z"), now, zone, uk))
    }

    @Test
    fun relative_previousYear_includesYear() {
        assertEquals(RelativeLabel.Date("3 Dec 2025"), TimeLabels.relative(at("2025-12-03T10:00:00Z"), now, zone, uk))
    }

    @Test
    fun relative_futureClockSkew_isTreatedAsToday() {
        val label = TimeLabels.relative(at("2026-12-06T10:00:00Z"), now, zone, uk)
        assertEquals(RelativeLabel.Time::class, label::class)
    }

    @Test
    fun headerDate_isFullWeekdayAndMonth() {
        assertEquals("Saturday, 5 December", TimeLabels.headerDate(LocalDate.of(2026, 12, 5), uk))
    }

    @Test
    fun timeOrDate_switchesOnDay() {
        assertEquals("09:30", TimeLabels.timeOrDate(at("2026-12-05T09:30:00Z"), now, zone, uk))
        assertEquals("28 Nov", TimeLabels.timeOrDate(at("2026-11-28T09:30:00Z"), now, zone, uk))
    }

    @Test
    fun dayAndTime_addsTheDateWhenNotToday() {
        assertEquals("09:30", TimeLabels.dayAndTime(at("2026-12-05T09:30:00Z"), now, zone, uk))
        assertEquals("28 Nov, 09:30", TimeLabels.dayAndTime(at("2026-11-28T09:30:00Z"), now, zone, uk))
        assertEquals("28 Nov 2025, 09:30", TimeLabels.dayAndTime(at("2025-11-28T09:30:00Z"), now, zone, uk))
    }
}
