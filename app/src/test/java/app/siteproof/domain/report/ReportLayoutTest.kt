package app.siteproof.domain.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ReportLayoutTest {

    private val page = PageSize.A4
    private val layout = ReportLayout(page, FixedWidthMeasurer)
    private val contentBottom = page.height - ReportLayout.BOTTOM_MARGIN

    private fun document(
        sections: List<ReportSection>,
        summary: String? = "summary",
        business: ReportBusiness? = null,
    ) = ReportDocument(
        overline = "WORK REPORT",
        title = "Panel upgrade",
        subtitle = "Rivera residence · 14 Elm St",
        meta = "5 Dec 2026",
        summary = summary,
        sections = sections,
        emptyText = "Nothing has been recorded on this job yet.",
        footer = "Panel upgrade · Prepared 12 Dec 2026",
        pageLabel = { p, n -> "Page $p of $n" },
        business = business,
    )

    private fun photos(count: Int, time: String? = "08:22", aspect: Float = 4f / 3f) =
        ReportItem.Photos(time, (1..count).map { ReportPhoto("photos/job/$it.jpg", aspect, null) })

    private fun body(pages: List<ReportPage>) = pages.flatMap { it.elements }.filterIsInstance<TextBox>()
    private fun withoutFooter(p: ReportPage) = p.elements.filterNot { it is TextBox && it.role == TextRole.FOOTER }

    private val letterhead = ReportBusiness(
        name = "Rivera Electric",
        lines = listOf("12 Main St, Springfield", "555 0100 · jo@rivera.example", "Licence no. EC-12345"),
        logo = ReportLogo("branding/logo-1.png", 2f),
    )

    @Test
    fun letterhead_isOnTheFirstPageOnly_aboveTheTitle() {
        val pages = layout.layout(document(listOf(ReportSection("Friday", listOf(photos(12)))), business = letterhead))
        val first = pages.first()

        val logo = first.elements.filterIsInstance<ImageBox>().first()
        assertEquals("branding/logo-1.png", logo.relativePath)
        assertEquals(ReportLayout.MARGIN, logo.x)
        assertEquals(ReportLayout.MARGIN, logo.y)
        assertEquals(ReportLayout.LOGO_HEIGHT, logo.height)
        assertEquals(ReportLayout.LOGO_HEIGHT * 2f, logo.width)
        assertFalse("a missing logo is left out, not shown as a grey box", logo.showWhenMissing)

        val texts = first.elements.filterIsInstance<TextBox>()
        val head = texts.filter { it.role == TextRole.BUSINESS || it.role == TextRole.CONTACT }
        assertEquals(listOf("Rivera Electric") + letterhead.lines, head.map { it.text })
        head.forEach {
            assertTrue("right of the logo", it.x >= logo.x + logo.width)
            assertTrue("right-aligned", it.alignEnd)
            assertEquals(page.width - ReportLayout.MARGIN, it.x + it.width, 0.01f)
        }
        val overline = texts.first { it.role == TextRole.OVERLINE }
        assertTrue("title block starts below the letterhead", overline.y >= maxOf(logo.y + logo.height, head.maxOf { it.y + it.height }))
        pages.drop(1).forEach { p ->
            assertTrue(p.elements.none { it is TextBox && (it.role == TextRole.BUSINESS || it.role == TextRole.CONTACT) })
            assertTrue(p.elements.none { it is ImageBox && it.relativePath.startsWith("branding/") })
        }
    }

    @Test
    fun aVeryWideLogo_isCapped_andKeepsItsShape() {
        val wide = layout.layout(document(emptyList(), business = letterhead.copy(logo = ReportLogo("branding/logo-1.png", 6f))))
        val logo = wide.first().elements.filterIsInstance<ImageBox>().single()
        assertEquals(ReportLayout.LOGO_MAX_WIDTH, logo.width)
        assertEquals(6f, logo.width / logo.height, 0.001f)
    }

    @Test
    fun withoutALogo_theBusinessUsesTheFullWidth() {
        val pages = layout.layout(document(emptyList(), business = letterhead.copy(logo = null)))
        assertTrue(pages.first().elements.none { it is ImageBox })
        val name = pages.first().elements.filterIsInstance<TextBox>().first { it.role == TextRole.BUSINESS }
        assertEquals(ReportLayout.MARGIN, name.x)
        assertEquals(page.width - 2 * ReportLayout.MARGIN, name.width)
    }

    @Test
    fun noLetterhead_theTitleBlockStartsAtTheTopMargin() {
        val first = layout.layout(document(emptyList())).first()
        assertEquals(ReportLayout.MARGIN, first.elements.filterIsInstance<TextBox>().first { it.role == TextRole.OVERLINE }.y)
    }

    @Test
    fun firstPage_startsWithTheHeader_andEveryPageHasItsNumber() {
        val pages = layout.layout(document(listOf(ReportSection("Friday", listOf(photos(12))))))

        val first = pages.first().elements.filterIsInstance<TextBox>().map { it.role }
        assertEquals(listOf(TextRole.OVERLINE, TextRole.TITLE, TextRole.SUBTITLE, TextRole.META, TextRole.SUMMARY), first.take(5))
        assertTrue("12 photos need more than one page", pages.size > 1)
        pages.forEachIndexed { i, p ->
            assertEquals(i + 1, p.number)
            val footers = p.elements.filterIsInstance<TextBox>().filter { it.role == TextRole.FOOTER }.map { it.text }
            assertEquals(listOf("Panel upgrade · Prepared 12 Dec 2026", "Page ${i + 1} of ${pages.size}"), footers)
        }
    }

    @Test
    fun nothingRunsIntoTheFooter_andPhotosKeepTheirShape() {
        val pages = layout.layout(
            document(
                listOf(
                    ReportSection("Friday", listOf(photos(7), photos(3, aspect = 0.75f), ReportItem.Text("09:10", "Note"))),
                    ReportSection("Saturday", listOf(photos(5, aspect = 2.5f))),
                ),
            ),
        )
        pages.forEach { p ->
            withoutFooter(p).forEach { e ->
                assertTrue("$e ends below the content area", e.y + e.height <= contentBottom + 0.01f)
                assertTrue("$e starts above the margin", e.y >= ReportLayout.MARGIN - 0.01f)
                assertTrue("$e is past the right margin", e.x + e.width <= page.width - ReportLayout.MARGIN + 0.01f)
            }
        }
        val images = pages.flatMap { it.elements }.filterIsInstance<ImageBox>()
        assertEquals(15, images.size)
        val aspects = listOf(4f / 3f, 0.75f, 2.5f)
        images.forEach { img -> assertTrue("$img lost its shape", aspects.any { kotlin.math.abs(img.width / img.height - it) < 0.01f }) }
    }

    @Test
    fun aDayHeading_isNeverLeftAloneAtTheFootOfAPage() {
        val sections = (1..12).map { day -> ReportSection("Day $day", listOf(photos(2), ReportItem.Text("10:00", "Checked"))) }
        val pages = layout.layout(document(sections))

        assertTrue(pages.size > 2)
        pages.forEach { p ->
            val last = withoutFooter(p).maxByOrNull { it.y }
            assertTrue("page ${p.number} ends with a heading", !(last is TextBox && last.role == TextRole.HEADING))
            withoutFooter(p).forEach { e -> assertTrue("$e runs into the footer", e.y + e.height <= contentBottom + 0.01f) }
        }
        assertEquals((1..12).map { "Day $it" }, body(pages).filter { it.role == TextRole.HEADING }.map { it.text })
    }

    @Test
    fun aDayThatStartsNearTheFootOfAPage_neverRunsIntoTheFooter() {
        // Notes of every length push the next day's heading through every position near the page foot.
        val perLine = ((page.width - 2 * ReportLayout.MARGIN) / FixedWidthMeasurer.CHAR).toInt()
        (1..45).forEach { lines ->
            val note = "x".repeat(perLine * lines)
            val pages = layout.layout(
                document(
                    listOf(
                        ReportSection("Day 1", listOf(ReportItem.Text(null, note))),
                        ReportSection("Day 2", listOf(ReportItem.Text(null, "Checked"))),
                    ),
                ),
            )
            pages.forEach { p ->
                withoutFooter(p).forEach { e -> assertTrue("$lines lines: $e runs into the footer", e.y + e.height <= contentBottom + 0.01f) }
            }
        }
    }

    @Test
    fun aLongNote_continuesOnTheNextPage_withNoWordsLost() {
        val words = (1..2500).joinToString(" ") { "word$it" }
        val pages = layout.layout(document(listOf(ReportSection("Friday", listOf(photos(1), ReportItem.Text("09:10", words))))))

        assertTrue(pages.size >= 3)
        val text = body(pages).filter { it.role == TextRole.BODY }.joinToString(" ") { it.text }
        assertEquals(words, text)
        assertEquals("time shown once, beside the start", 1, body(pages).count { it.role == TextRole.TIME && it.text == "09:10" })
    }

    @Test
    fun paragraphsOfANote_areKeptAsSeparateLines() {
        val pages = layout.layout(document(listOf(ReportSection("Friday", listOf(ReportItem.Text(null, "First\n\nSecond\n"))))))

        assertEquals(listOf("First", "Second"), body(pages).filter { it.role == TextRole.BODY }.map { it.text })
    }

    @Test
    fun withoutTimes_itemsUseTheFullWidth() {
        val pages = layout.layout(document(listOf(ReportSection("Friday", listOf(ReportItem.Text(null, "Note"))))))
        val note = body(pages).single { it.role == TextRole.BODY }

        assertEquals(ReportLayout.MARGIN, note.x, 0.01f)
        assertTrue(body(pages).none { it.role == TextRole.TIME })

        val timed = layout.layout(document(listOf(ReportSection("Friday", listOf(ReportItem.Text("09:10", "Note"))))))
        assertEquals(ReportLayout.MARGIN + ReportLayout.TIME_COLUMN, body(timed).single { it.role == TextRole.BODY }.x, 0.01f)
    }

    @Test
    fun aSectionWithoutTimes_usesTheFullWidth_evenWhenOthersHaveTimes() {
        val pages = layout.layout(
            document(
                listOf(
                    ReportSection("Job notes", listOf(ReportItem.Text(null, "Quote a surge protector"))),
                    ReportSection("Friday", listOf(ReportItem.Text("09:10", "Checked"))),
                ),
            ),
        )
        val texts = body(pages).filter { it.role == TextRole.BODY }.associateBy { it.text }

        assertEquals(ReportLayout.MARGIN, texts.getValue("Quote a surge protector").x, 0.01f)
        assertEquals(ReportLayout.MARGIN + ReportLayout.TIME_COLUMN, texts.getValue("Checked").x, 0.01f)
    }

    @Test
    fun measurement_putsItsValueOnTheRight() {
        val pages = layout.layout(document(listOf(ReportSection("Friday", listOf(ReportItem.Measurement("09:35", "Clearance", "3.2 m"))))))
        val label = body(pages).single { it.role == TextRole.LABEL }
        val value = body(pages).single { it.role == TextRole.VALUE }

        assertEquals(label.y, value.y, 0.01f)
        assertTrue(value.alignEnd)
        assertEquals(page.width - ReportLayout.MARGIN, value.x + value.width, 0.01f)
    }

    @Test
    fun emptyReport_saysSo_onOnePage() {
        val pages = layout.layout(document(emptyList(), summary = null))

        assertEquals(1, pages.size)
        assertEquals(listOf("Nothing has been recorded on this job yet."), body(pages).filter { it.role == TextRole.EMPTY }.map { it.text })
    }

    @Test
    fun paperSize_followsTheCountry() {
        assertEquals(PageSize.LETTER, PageSize.forLocale(Locale.US))
        assertEquals(PageSize.LETTER, PageSize.forLocale(Locale.CANADA))
        assertEquals(PageSize.A4, PageSize.forLocale(Locale.UK))
        assertEquals(PageSize.A4, PageSize.forLocale(Locale.GERMANY))
        assertEquals(PageSize.A4, PageSize.forLocale(Locale.ENGLISH)) // no country: A4
        assertNotEquals(PageSize.A4, PageSize.LETTER)
    }
}
