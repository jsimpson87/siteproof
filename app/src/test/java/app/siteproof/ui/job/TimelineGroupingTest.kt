package app.siteproof.ui.job

import app.siteproof.domain.model.EntryKind
import app.siteproof.domain.model.TimelineEntry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class TimelineGroupingTest {

    private fun entry(id: String, at: String) =
        TimelineEntry(id, EntryKind.PHOTO, null, null, Instant.parse(at), emptyList())

    @Test
    fun groupsByLocalDay_newestDayFirst_entriesOldestFirst() {
        val zone = ZoneId.of("America/New_York")
        val groups = groupByDay(
            listOf(
                entry("b", "2026-12-15T15:00:00Z"),
                entry("a", "2026-12-15T13:00:00Z"),
                // 02:00 UTC on the 15th is still the 14th in New York.
                entry("late", "2026-12-15T02:00:00Z"),
            ),
            zone,
        )
        assertEquals(listOf(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 14)), groups.map { it.first })
        assertEquals(listOf("a", "b"), groups[0].second.map { it.id })
        assertEquals(listOf("late"), groups[1].second.map { it.id })
    }
}
