package app.siteproof.domain

import app.siteproof.domain.model.EntryItem
import app.siteproof.domain.model.JobTimeline
import app.siteproof.domain.model.Measurement
import app.siteproof.domain.model.Note
import app.siteproof.domain.model.Photo
import app.siteproof.domain.model.PhotoBurst
import app.siteproof.domain.model.TimelineItem
import app.siteproof.domain.model.VoiceItem
import app.siteproof.domain.model.VoiceNote
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class JobTimelineTest {

    private fun photo(id: String, at: String) = Photo(id, "job", "photos/job/$id.jpg", Instant.parse(at), 4, 3, null)
    private fun note(id: String, at: String) = Note(id, "job", "text", Instant.parse(at), Instant.parse(at))
    private fun measurement(id: String, at: String) =
        Measurement(id, "job", "Width", "1.2 m", Instant.parse(at), Instant.parse(at))

    /** Each card as a list of ids: a burst lists its photos, an entry its own id. */
    private fun shape(items: List<TimelineItem>): List<List<String>> = items.map { item ->
        when (item) {
            is PhotoBurst -> item.photos.map { it.id }
            is EntryItem -> listOf(item.entry.id)
            is VoiceItem -> listOf(item.voiceNote.id)
        }
    }

    @Test
    fun empty_givesNoDays() {
        assertEquals(emptyList<Any>(), JobTimeline.build(emptyList(), emptyList(), ZoneOffset.UTC))
    }

    @Test
    fun photosMinutesApart_formOneBurst_andAGapStartsANewOne() {
        val days = JobTimeline.build(
            listOf(
                photo("a", "2026-12-05T08:22:00Z"),
                photo("b", "2026-12-05T08:24:00Z"),
                photo("c", "2026-12-05T08:29:00Z"), // 5 min after b: same burst
                photo("d", "2026-12-05T09:10:00Z"),
            ),
            zone = ZoneOffset.UTC,
        )
        assertEquals(1, days.size)
        assertEquals(listOf(listOf("a", "b", "c"), listOf("d")), shape(days.single().items))
        assertEquals(Instant.parse("2026-12-05T08:22:00Z"), days.single().bursts.first().startedAt)
    }

    @Test
    fun inputOrderDoesNotMatter() {
        val days = JobTimeline.build(
            listOf(photo("late", "2026-12-05T09:00:00Z"), photo("early", "2026-12-05T08:00:00Z")),
            zone = ZoneOffset.UTC,
        )
        assertEquals(listOf("early", "late"), days.single().bursts.flatMap { it.photos }.map { it.id })
    }

    @Test
    fun daysFollowTheLocalZone_andABurstNeverCrossesMidnight() {
        val zone = ZoneId.of("America/New_York") // UTC-5 in December
        val days = JobTimeline.build(
            listOf(
                photo("before", "2026-12-06T04:58:00Z"), // 23:58 on the 5th, local
                photo("after", "2026-12-06T05:01:00Z"), // 00:01 on the 6th, local
            ),
            zone = zone,
        )
        assertEquals(listOf(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 6)), days.map { it.date })
        assertEquals(listOf(1, 1), days.map { it.bursts.size })
    }

    @Test
    fun notesAndMeasurements_takeTheirPlaceInTime_andSplitABurst() {
        val days = JobTimeline.build(
            photos = listOf(
                photo("p1", "2026-12-05T08:22:00Z"),
                photo("p2", "2026-12-05T08:23:00Z"),
                photo("p3", "2026-12-05T08:25:00Z"), // within the gap, but after the note
            ),
            entries = listOf(
                measurement("m", "2026-12-05T09:35:00Z"),
                note("n", "2026-12-05T08:24:00Z"),
            ),
            zone = ZoneOffset.UTC,
        )
        assertEquals(listOf(listOf("p1", "p2"), listOf("n"), listOf("p3"), listOf("m")), shape(days.single().items))
        assertEquals(Instant.parse("2026-12-05T09:35:00Z"), days.single().items.last().at)
    }

    @Test
    fun entriesAlone_areGroupedByDay_andAPhotoAtTheSameMomentComesFirst() {
        val days = JobTimeline.build(
            photos = listOf(photo("p", "2026-12-06T10:00:00Z")),
            entries = listOf(
                note("same", "2026-12-06T10:00:00Z"),
                note("yesterday", "2026-12-05T16:00:00Z"),
            ),
            zone = ZoneOffset.UTC,
        )
        assertEquals(listOf(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 6)), days.map { it.date })
        assertEquals(listOf(listOf(listOf("yesterday")), listOf(listOf("p"), listOf("same"))), days.map { shape(it.items) })
    }

    @Test
    fun voiceNotes_takeTheirPlaceInTime_andSplitABurst() {
        fun voice(id: String, at: String) = VoiceNote(id, "job", "voice/job/$id.m4a", 42_000, Instant.parse(at))
        val days = JobTimeline.build(
            photos = listOf(photo("p1", "2026-12-05T08:22:00Z"), photo("p2", "2026-12-05T08:24:00Z")),
            entries = listOf(note("n", "2026-12-05T09:00:00Z")),
            voiceNotes = listOf(voice("v1", "2026-12-05T08:23:00Z"), voice("v2", "2026-12-05T09:00:00Z")),
            zone = ZoneOffset.UTC,
        )
        assertEquals(
            listOf(listOf("p1"), listOf("v1"), listOf("p2"), listOf("n"), listOf("v2")),
            shape(days.single().items),
        )
    }
}
