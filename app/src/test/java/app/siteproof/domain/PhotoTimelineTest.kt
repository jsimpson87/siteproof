package app.siteproof.domain

import app.siteproof.domain.model.Photo
import app.siteproof.domain.model.PhotoTimeline
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class PhotoTimelineTest {

    private fun photo(id: String, at: String) = Photo(id, "job", "photos/job/$id.jpg", Instant.parse(at), 4, 3, null)

    @Test
    fun empty_givesNoDays() {
        assertEquals(emptyList<Any>(), PhotoTimeline.build(emptyList(), ZoneOffset.UTC))
    }

    @Test
    fun photosMinutesApart_formOneBurst_andAGapStartsANewOne() {
        val days = PhotoTimeline.build(
            listOf(
                photo("a", "2026-12-05T08:22:00Z"),
                photo("b", "2026-12-05T08:24:00Z"),
                photo("c", "2026-12-05T08:29:00Z"), // 5 min after b: same burst
                photo("d", "2026-12-05T09:10:00Z"),
            ),
            ZoneOffset.UTC,
        )
        assertEquals(1, days.size)
        assertEquals(listOf(listOf("a", "b", "c"), listOf("d")), days.single().bursts.map { b -> b.photos.map { it.id } })
        assertEquals(Instant.parse("2026-12-05T08:22:00Z"), days.single().bursts.first().startedAt)
    }

    @Test
    fun inputOrderDoesNotMatter() {
        val days = PhotoTimeline.build(
            listOf(photo("late", "2026-12-05T09:00:00Z"), photo("early", "2026-12-05T08:00:00Z")),
            ZoneOffset.UTC,
        )
        assertEquals(listOf("early", "late"), days.single().bursts.flatMap { it.photos }.map { it.id })
    }

    @Test
    fun daysFollowTheLocalZone_andABurstNeverCrossesMidnight() {
        val zone = ZoneId.of("America/New_York") // UTC-5 in December
        val days = PhotoTimeline.build(
            listOf(
                photo("before", "2026-12-06T04:58:00Z"), // 23:58 on the 5th, local
                photo("after", "2026-12-06T05:01:00Z"), // 00:01 on the 6th, local
            ),
            zone,
        )
        assertEquals(listOf(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 6)), days.map { it.date })
        assertEquals(listOf(1, 1), days.map { it.bursts.size })
    }
}
