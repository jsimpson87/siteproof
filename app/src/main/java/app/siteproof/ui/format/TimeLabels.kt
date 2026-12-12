package app.siteproof.ui.format

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** How a past moment is labelled in lists: "10:42", "Yesterday", "Mon", "28 Nov", "28 Nov 2025". */
sealed interface RelativeLabel {
    data class Time(val text: String) : RelativeLabel
    data object Yesterday : RelativeLabel
    data class Weekday(val text: String) : RelativeLabel
    data class Date(val text: String) : RelativeLabel
}

/** Pure, locale-aware time labels (no Android types, unit-tested). */
object TimeLabels {

    fun relative(instant: Instant, now: Instant, zone: ZoneId, locale: Locale): RelativeLabel {
        val day = instant.atZone(zone).toLocalDate()
        val today = now.atZone(zone).toLocalDate()
        val daysAgo = ChronoUnit.DAYS.between(day, today)
        return when {
            daysAgo <= 0L -> RelativeLabel.Time(time(instant, zone, locale))
            daysAgo == 1L -> RelativeLabel.Yesterday
            daysAgo < 7L -> RelativeLabel.Weekday(DateTimeFormatter.ofPattern("EEE", locale).format(day))
            day.year == today.year -> RelativeLabel.Date(DateTimeFormatter.ofPattern("d MMM", locale).format(day))
            else -> RelativeLabel.Date(DateTimeFormatter.ofPattern("d MMM yyyy", locale).format(day))
        }
    }

    /** Short local time, e.g. "08:15" or "8:15 AM" depending on locale. */
    fun time(instant: Instant, zone: ZoneId, locale: Locale): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(instant.atZone(zone))

    /** Header date, e.g. "Friday, 5 December". */
    fun headerDate(date: LocalDate, locale: Locale): String =
        DateTimeFormatter.ofPattern("EEEE, d MMMM", locale).format(date)

    /** "08:15" today, otherwise a short date ("28 Nov"); used in status lines. */
    fun timeOrDate(instant: Instant, now: Instant, zone: ZoneId, locale: Locale): String {
        val sameDay = instant.atZone(zone).toLocalDate() == now.atZone(zone).toLocalDate()
        return if (sameDay) time(instant, zone, locale)
        else DateTimeFormatter.ofPattern("d MMM", locale).format(instant.atZone(zone))
    }

    /** "08:15" today, "28 Nov, 08:15" earlier this year, else "28 Nov 2025, 08:15". */
    fun dayAndTime(instant: Instant, now: Instant, zone: ZoneId, locale: Locale): String {
        val at = instant.atZone(zone)
        val today = now.atZone(zone).toLocalDate()
        val time = time(instant, zone, locale)
        return when {
            at.toLocalDate() == today -> time
            at.year == today.year -> DateTimeFormatter.ofPattern("d MMM", locale).format(at) + ", " + time
            else -> DateTimeFormatter.ofPattern("d MMM yyyy", locale).format(at) + ", " + time
        }
    }
}
