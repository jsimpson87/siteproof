package app.siteproof.data.report

import android.content.Context
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.data.files.MediaStorage
import app.siteproof.data.files.PhotoLoader
import app.siteproof.data.files.TestImages
import app.siteproof.domain.report.ImageBox
import app.siteproof.domain.report.PageSize
import app.siteproof.domain.report.ReportBusiness
import app.siteproof.domain.report.ReportDocument
import app.siteproof.domain.report.ReportLogo
import app.siteproof.domain.report.ReportItem
import app.siteproof.domain.report.ReportLayout
import app.siteproof.domain.report.ReportPhoto
import app.siteproof.domain.report.ReportSection
import app.siteproof.domain.report.TextBox
import app.siteproof.domain.report.TextRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReportGeneratorTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val now = Instant.parse("2026-12-12T10:00:00Z")
    private val output = FakePdfOutput()
    private lateinit var media: File
    private lateinit var outDir: File
    private lateinit var generator: ReportGenerator

    @Before
    fun setUp() {
        media = temp.newFolder("media")
        outDir = temp.newFolder("reports")
        val context = ApplicationProvider.getApplicationContext<Context>()
        generator = ReportGenerator(
            ReportStyle(context),
            PhotoLoader(MediaStorage(media), Dispatchers.Unconfined),
            output,
            outDir,
            Clock.fixed(now, ZoneOffset.UTC),
            Dispatchers.Unconfined,
        )
        TestImages.jpeg(File(media, "photos/job/a.jpg"), width = 400, height = 300)
    }

    private fun document(photos: List<String> = listOf("photos/job/a.jpg"), note: String = "Breaker discoloured on the line side.") =
        ReportDocument(
            overline = "WORK REPORT",
            title = "Panel upgrade",
            subtitle = "Rivera residence · 14 Elm St",
            meta = "5 Dec 2026",
            summary = "1 photo · 1 note",
            sections = listOf(
                ReportSection(
                    "Saturday, 5 December 2026",
                    listOf(
                        ReportItem.Photos("08:22", photos.map { ReportPhoto(it, 4f / 3f, null) }),
                        ReportItem.Text("09:10", note),
                    ),
                ),
            ),
            emptyText = "Nothing yet",
            footer = "Panel upgrade · Prepared 12 Dec 2026",
            pageLabel = { p, n -> "Page $p of $n" },
        )

    private fun write(doc: ReportDocument = document()) =
        runBlocking { generator.write(doc, PageSize.A4, "Panel upgrade - work report.pdf", "Photo unavailable") }

    @Test
    fun write_makesTheFile_withEveryPageDrawn() {
        val report = write()

        assertEquals("Panel upgrade - work report.pdf", report.file.name)
        assertEquals(outDir, report.file.parentFile!!.parentFile)
        assertEquals("%PDF-fake pages=1\n", report.file.readText())
        assertEquals(1, report.pageCount)
        assertEquals(report.file.length(), report.sizeBytes)
        assertEquals(listOf(1), output.lastPhotosPerPage)
        assertFalse("no temporary file left", report.file.parentFile!!.listFiles()!!.any { it.name.endsWith(".part") })
    }

    @Test
    fun realTextMeasuring_wrapsLongNotes_andFlowsOntoMorePages() {
        val long = (1..900).joinToString(" ") { "word$it" }
        val report = write(document(note = long))

        assertTrue(report.pageCount >= 2)
        assertEquals(report.pageCount, output.lastPages.size)
        val bodies = report.pages.flatMap { it.elements }.filterIsInstance<TextBox>().filter { it.role == TextRole.BODY }
        assertEquals(long, bodies.joinToString(" ") { it.text })
        bodies.forEach { assertTrue(it.y + it.height <= PageSize.A4.height - ReportLayout.BOTTOM_MARGIN + 0.5f) }
    }

    @Test
    fun aMissingPhoto_isDrawnAsAPlaceholder_notAFailure() {
        val report = write(document(photos = listOf("photos/job/a.jpg", "photos/job/gone.jpg")))

        assertEquals(2, report.pages.flatMap { it.elements }.count { it is ImageBox })
        assertEquals("only the readable photo is drawn as an image", listOf(1), output.lastPhotosPerPage)
    }

    @Test
    fun aBusinessLogo_isDrawnAtTheTop_andAMissingOneIsSimplyLeftOut() {
        TestImages.jpeg(File(media, "branding/logo-1.jpg"), width = 200, height = 100)
        val withLogo = document().copy(business = ReportBusiness("Rivera Electric", listOf("555 0100"), ReportLogo("branding/logo-1.jpg", 2f)))
        val drawn = write(withLogo)
        val logo = drawn.pages.first().elements.filterIsInstance<ImageBox>().first { it.relativePath.startsWith("branding/") }
        fun centre() = output.lastPages.first().getPixel((logo.x + logo.width / 2).toInt(), (logo.y + logo.height / 2).toInt())
        assertEquals("logo and photo drawn", listOf(2), output.lastPhotosPerPage)
        assertTrue("the logo's colour is on the page", centre() != Color.WHITE)

        write(withLogo.copy(business = withLogo.business!!.copy(logo = ReportLogo("branding/gone.png", 2f))))
        assertEquals("only the photo", listOf(1), output.lastPhotosPerPage)
        assertEquals("no grey placeholder where the logo would be", Color.WHITE, centre())
    }

    @Test
    fun aFailedWrite_leavesNothingBehind() {
        output.failWith = IOException("disk full")
        try {
            write()
            fail("expected the failure to reach the caller")
        } catch (e: IOException) {
            assertEquals("disk full", e.message)
        }
        assertEquals(emptyList<File>(), outDir.listFiles()!!.toList())
    }

    @Test
    fun reportsOlderThanADay_areClearedOut_newerOnesKept() {
        val old = File(outDir, "old").apply { mkdirs(); File(this, "a.pdf").writeText("x") }
        old.setLastModified(now.minusSeconds(25 * 3600).toEpochMilli())
        val recent = File(outDir, "recent").apply { mkdirs(); File(this, "b.pdf").writeText("x") }
        recent.setLastModified(now.minusSeconds(3600).toEpochMilli())

        write()

        assertFalse(old.exists())
        assertTrue(recent.exists())
    }

    @Test
    fun preview_drawsThePageAtTheRequestedWidth_withThePhotoOnIt() {
        val page = write().pages.single()
        val bitmap = runBlocking { generator.preview(page, PageSize.A4, 600, "Photo unavailable") }

        assertEquals(600, bitmap.width)
        assertEquals(849, bitmap.height) // A4 shape: 841.89 / 595.28 × 600, rounded
        val photo = page.elements.filterIsInstance<ImageBox>().single()
        val scale = 600 / PageSize.A4.width
        val centre = bitmap.getPixel(((photo.x + photo.width / 2) * scale).toInt(), ((photo.y + photo.height / 2) * scale).toInt())
        // The test photo is copper (180, 71, 15); JPEG and scaling shift it slightly.
        assertTrue("photo drawn: ${Integer.toHexString(centre)}", kotlin.math.abs(Color.red(centre) - 180) < 16 && kotlin.math.abs(Color.green(centre) - 71) < 16 && kotlin.math.abs(Color.blue(centre) - 15) < 16)
        // The title is drawn: the band where it sits is not all white.
        val title = page.elements.filterIsInstance<TextBox>().single { it.role == TextRole.TITLE }
        val inked = (0 until 600).count { x -> bitmap.getPixel(x, ((title.y + title.height / 2) * scale).toInt()) != Color.WHITE }
        assertTrue("title drawn", inked > 10)
    }

    @Test
    fun discard_removesOnlyThatReportsFolder() {
        val first = write()
        val second = write()

        generator.discard(first)

        assertFalse(first.file.exists())
        assertTrue(second.file.exists())
    }
}
