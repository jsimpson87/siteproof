package app.siteproof.domain.report

import app.siteproof.domain.model.BusinessDetails
import app.siteproof.domain.model.BusinessProfile
import app.siteproof.domain.model.JobStatus
import app.siteproof.domain.model.Measurement
import app.siteproof.domain.model.Note
import app.siteproof.domain.model.Photo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

class ReportBuilderTest {

    private val locale = Locale.UK
    private val zone = ZoneOffset.UTC
    private val now = Instant.parse("2026-12-12T10:00:00Z")

    private fun photo(id: String, at: String, w: Int? = 4000, h: Int? = 3000, caption: String? = null) =
        Photo(id, "job", "photos/job/$id.jpg", Instant.parse(at), w, h, caption)
    private fun note(id: String, at: String, text: String = "Breaker discoloured") =
        Note(id, "job", text, Instant.parse(at), Instant.parse(at))
    private fun measurement(id: String, at: String) =
        Measurement(id, "job", "Service drop clearance", "3.2 m", Instant.parse(at), Instant.parse(at))

    private val photos = listOf(photo("a", "2026-12-05T08:22:00Z"), photo("b", "2026-12-05T08:23:00Z"))
    private val entries = listOf(note("n", "2026-12-05T09:10:00Z"), measurement("m", "2026-12-06T09:35:00Z"))

    private fun build(
        job: app.siteproof.domain.model.Job = testJob(),
        photos: List<Photo> = this.photos,
        entries: List<app.siteproof.domain.model.JobEntry> = this.entries,
        options: ReportOptions = ReportOptions(),
        business: BusinessProfile = BusinessProfile(),
    ) = ReportBuilder.build(job, photos, entries, options, TestReportStrings, now, zone, locale, business)

    private val rivera = BusinessProfile(
        BusinessDetails(" Rivera Electric ", "555 0100", "jo@rivera.example", "12 Main St\nSpringfield", "EC-12345"),
        logoPath = "branding/logo-1.png",
        logoAspect = 2.5f,
    )

    @Test
    fun noBusinessProfile_noLetterhead_andTheFooterIsAsBefore() {
        val doc = build()
        assertNull(doc.business)
        assertEquals("Panel upgrade, 200 A · Prepared 12 Dec 2026", doc.footer)
    }

    @Test
    fun aBusinessProfile_becomesTheLetterhead_andSignsTheFooter() {
        val doc = build(business = rivera)

        assertEquals(
            ReportBusiness(
                name = "Rivera Electric",
                lines = listOf("12 Main St, Springfield", "555 0100 · jo@rivera.example", "Licence no. EC-12345"),
                logo = ReportLogo("branding/logo-1.png", 2.5f),
            ),
            doc.business,
        )
        assertEquals("Panel upgrade, 200 A · Prepared by Rivera Electric, 12 Dec 2026", doc.footer)
    }

    @Test
    fun onlyWhatWasFilledIn_isShown() {
        val doc = build(business = BusinessProfile(BusinessDetails(email = "jo@rivera.example")))
        assertEquals(ReportBusiness(name = null, lines = listOf("jo@rivera.example"), logo = null), doc.business)
        assertEquals("Panel upgrade, 200 A · Prepared 12 Dec 2026", doc.footer)

        val logoOnly = build(business = BusinessProfile(logoPath = "branding/logo-1.png", logoAspect = 1f))
        assertEquals(ReportBusiness(name = null, lines = emptyList(), logo = ReportLogo("branding/logo-1.png", 1f)), logoOnly.business)
    }

    @Test
    fun everythingByDay_inTimeOrder_withJobNotesFirst() {
        val doc = build(job = testJob(notes = "Customer asked for a surge protector."))

        assertEquals("Panel upgrade, 200 A", doc.title)
        assertEquals("Rivera residence · 14 Elm St", doc.subtitle)
        assertEquals("5 Dec 2026 – 6 Dec 2026", doc.meta)
        assertEquals("2 photos · 1 note · 1 measurement", doc.summary)
        assertEquals("Panel upgrade, 200 A · Prepared 12 Dec 2026", doc.footer)
        assertEquals("Page 2 of 3", doc.pageLabel(2, 3))

        assertEquals(
            listOf(
                "Job notes",
                ReportBuilder.dayHeading(LocalDate.of(2026, 12, 5), locale),
                ReportBuilder.dayHeading(LocalDate.of(2026, 12, 6), locale),
            ),
            doc.sections.map { it.heading },
        )
        assertEquals(listOf(ReportItem.Text(null, "Customer asked for a surge protector.")), doc.sections[0].items)
        val day1 = doc.sections[1].items
        assertEquals(2, day1.size)
        assertEquals("08:22", day1[0].time)
        assertEquals(listOf("photos/job/a.jpg", "photos/job/b.jpg"), (day1[0] as ReportItem.Photos).photos.map { it.relativePath })
        assertEquals(ReportItem.Text("09:10", "Breaker discoloured"), day1[1])
        assertEquals(listOf(ReportItem.Measurement("09:35", "Service drop clearance", "3.2 m")), doc.sections[2].items)
        assertFalse(doc.isEmpty)
    }

    @Test
    fun photosSwitchedOff_areLeftOutOfPagesAndSummary() {
        val doc = build(options = ReportOptions(includePhotos = false))

        assertTrue(doc.sections.flatMap { it.items }.none { it is ReportItem.Photos })
        assertEquals("1 note · 1 measurement", doc.summary)
        assertEquals("5 Dec 2026 – 6 Dec 2026", doc.meta)
    }

    @Test
    fun timesSwitchedOff_noItemHasATime() {
        val doc = build(options = ReportOptions(showTimes = false))

        assertTrue(doc.sections.flatMap { it.items }.all { it.time == null })
    }

    @Test
    fun completedJob_sayCompleted_andMissingClientOrAddressIsLeftOut() {
        assertEquals("5 Dec 2026 – 6 Dec 2026 · Completed", build(job = testJob(status = JobStatus.COMPLETED)).meta)
        assertEquals("14 Elm St", build(job = testJob(client = null)).subtitle)
        assertEquals("Rivera residence", build(job = testJob(address = " ")).subtitle)
        assertNull(build(job = testJob(client = null, address = null)).subtitle)
    }

    @Test
    fun emptyJob_isEmpty_withNoSummary_andDatedFromItsStart() {
        val doc = build(photos = emptyList(), entries = emptyList())

        assertTrue(doc.isEmpty)
        assertNull(doc.summary)
        assertEquals("5 Dec 2026", doc.meta)
        assertEquals("Nothing has been recorded on this job yet.", doc.emptyText)
    }

    @Test
    fun photoShape_comesFromItsSize_withSafeDefaults() {
        val doc = build(
            photos = listOf(
                photo("portrait", "2026-12-05T08:00:00Z", w = 3000, h = 4000, caption = "Before"),
                photo("unknown", "2026-12-05T08:01:00Z", w = null, h = null, caption = " "),
                photo("panorama", "2026-12-05T08:02:00Z", w = 9000, h = 1000),
            ),
            entries = emptyList(),
        )
        val shown = (doc.sections.single().items.single() as ReportItem.Photos).photos

        assertEquals(0.75f, shown[0].aspectRatio, 0.001f)
        assertEquals("Before", shown[0].caption)
        assertEquals(4f / 3f, shown[1].aspectRatio, 0.001f)
        assertNull(shown[1].caption)
        assertEquals(ReportBuilder.MAX_ASPECT, shown[2].aspectRatio, 0.001f)
    }
}
