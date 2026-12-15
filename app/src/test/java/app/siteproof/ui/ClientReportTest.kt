package app.siteproof.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.IntentCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.AppContainer
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.files.TestImages
import app.siteproof.data.report.FakePdfOutput
import app.siteproof.domain.model.ClientInput
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.NoteInput
import app.siteproof.ui.theme.SiteproofTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** R-1: making the client report from a job, previewing it, and sharing or saving the PDF. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ClientReportTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val pdf = FakePdfOutput(scale = 0.5f)

    private val container by lazy {
        AppContainer(
            context = ApplicationProvider.getApplicationContext<Context>(),
            clock = Clock.fixed(Instant.parse("2026-12-05T11:00:00Z"), ZoneOffset.UTC),
            databaseFactory = { Room.inMemoryDatabaseBuilder(it, SiteproofDatabase::class.java).build() },
            mediaRoot = temp.newFolder("media"),
            pdfOutput = pdf,
            settingsFile = temp.root.resolve("settings.preferences_pb"),
        )
    }

    /** Where the system "Save to" picker sends the PDF in these tests. */
    private val savedUri: Uri = Uri.parse("content://test.documents/Panel-report.pdf")
    private var pickedUri: Uri? = savedUri

    private val registryOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                @Suppress("UNCHECKED_CAST")
                dispatchResult(requestCode, pickedUri as O)
            }
        }
    }

    @After
    fun tearDown() = container.database.close()

    private fun job(title: String = "Panel upgrade", photos: Int = 2, note: String? = "Breaker discoloured"): String = runBlocking {
        val client = container.clientRepository.create(ClientInput("Rivera residence"))
        val id = container.jobRepository.create(JobInput(title, siteAddress = "14 Elm St", clientId = client))
        repeat(photos) { i ->
            val shot = TestImages.jpeg(temp.root.resolve("seed/$i.jpg"), width = 400, height = 300)
            container.photoRepository.addPhoto(id, shot, Instant.parse("2026-12-05T08:22:00Z").plusSeconds(i * 30L))
        }
        note?.let { container.entryRepository.add(id, NoteInput(it)) }
        id
    }

    private fun waitForText(text: String, substring: Boolean = false) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForDescription(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun openReport(title: String = "Panel upgrade") {
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                SiteproofTheme { SiteproofApp(container) }
            }
        }
        openReportFromJobs(title)
    }

    private fun openReportFromJobs(title: String = "Panel upgrade") {
        waitForText(title)
        compose.onAllNodesWithText(title).onFirst().performClick()
        waitForText("Edit")
        compose.onNodeWithText("Report").performClick()
        waitForText("Client report")
    }

    private fun waitForReport(pages: Int = 1) {
        waitForDescription("Report preview, page 1 of $pages")
        waitForText("Panel upgrade · $pages page", substring = true)
    }

    private fun option(label: String) = compose.onNode(hasText(label, substring = true) and isToggleable())

    @Test
    fun jobScreen_opensTheReport_withThePhotosAndNotesOnIt() {
        job()
        openReport()

        waitForReport()
        assertEquals("both photos drawn on the page", listOf(2), pdf.lastPhotosPerPage)
        waitForText("2 photos")
        option("Include photos").assertIsOn()
        option("Show capture times").assertIsOn()
        compose.onNodeWithText("Photos go in without their location data", substring = true).assertExists()
    }

    @Test
    fun theBusinessLogo_isOnTheReport_andLeftOffOnceRemoved() {
        job()
        val logo = TestImages.jpeg(temp.root.resolve("seed/logo.jpg"), width = 300, height = 100)
        runBlocking { logo.inputStream().use { container.businessProfileRepository.setLogo(it) } }
        openReport()

        waitForReport()
        assertEquals("logo and both photos drawn", listOf(3), pdf.lastPhotosPerPage)

        // Remove the logo the way a user does: Jobs → Settings → Business profile → Remove.
        compose.onNodeWithContentDescription("Back").performClick()
        waitForText("Edit")
        compose.onNodeWithContentDescription("Back").performClick()
        waitForDescription("Settings")
        compose.onNodeWithContentDescription("Settings").performClick()
        waitForText("Business profile")
        compose.onNodeWithText("Business profile").performClick()
        waitForText("Remove")
        compose.onNodeWithText("Remove").performClick()
        waitForText("No logo yet")
        compose.onNodeWithContentDescription("Close").performClick()
        waitForText("Business profile")
        compose.onNodeWithContentDescription("Back").performClick()

        val before = pdf.documents
        openReportFromJobs()
        compose.waitUntil(5_000) { pdf.documents > before }
        assertEquals("only the photos", listOf(2), pdf.lastPhotosPerPage)
    }

    @Test
    fun switchingPhotosOff_remakesTheReportWithoutThem() {
        job()
        openReport()
        waitForReport()
        val before = pdf.documents

        option("Include photos").performScrollTo().performClick()

        compose.waitUntil(5_000) { pdf.documents > before && pdf.lastPhotosPerPage.sum() == 0 }
        option("Include photos").assertIsOff()
        waitForReport()
    }

    @Test
    fun switchingTimesOff_remakesTheReport() {
        job()
        openReport()
        waitForReport()
        val before = pdf.documents

        option("Show capture times").performScrollTo().performClick()

        compose.waitUntil(5_000) { pdf.documents > before }
        option("Show capture times").assertIsOff()
    }

    @Test
    fun jobWithoutPhotos_cannotSwitchPhotosOn() {
        job(photos = 0)
        openReport()
        waitForReport()

        waitForText("No photos on this job yet")
        option("Include photos").assertIsOff().assertIsNotEnabled()
    }

    @Test
    fun share_handsThePdfToTheAppTheUserPicks() {
        job()
        openReport()
        waitForReport()

        compose.onNodeWithText("Share with client").performClick()

        val chooser = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)
        assertNotNull(send)
        assertEquals(Intent.ACTION_SEND, send!!.action)
        assertEquals("application/pdf", send.type)
        assertEquals("Panel upgrade – work report", send.getStringExtra(Intent.EXTRA_SUBJECT))
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val uri = IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java)!!
        assertEquals("content", uri.scheme)
        assertEquals(compose.activity.packageName + ".files", uri.authority)
        assertTrue(uri.toString(), uri.path!!.endsWith("/Panel upgrade - work report.pdf"))
        // The other app can read exactly the report through that link.
        val bytes = compose.activity.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        assertEquals("%PDF-fake pages=1\n", String(bytes))
    }

    @Test
    fun save_copiesThePdfWhereTheUserChose_andSaysSo() {
        job()
        val saved = ByteArrayOutputStream()
        shadowOf(compose.activity.contentResolver).registerOutputStream(savedUri, saved)
        openReport()
        waitForReport()

        compose.onNodeWithContentDescription("Save PDF to this phone").performClick()

        waitForText("Report saved")
        assertArrayEquals("%PDF-fake pages=1\n".toByteArray(), saved.toByteArray())
    }

    @Test
    fun save_thatFails_saysSo() {
        job()
        shadowOf(compose.activity.contentResolver).registerOutputStream(
            savedUri,
            object : OutputStream() {
                override fun write(b: Int) = throw IOException("card removed")
            },
        )
        openReport()
        waitForReport()

        compose.onNodeWithContentDescription("Save PDF to this phone").performClick()

        waitForText("Couldn’t save the report", substring = true)
    }

    @Test
    fun cancellingTheSavePicker_doesNothing() {
        job()
        pickedUri = null
        openReport()
        waitForReport()

        compose.onNodeWithContentDescription("Save PDF to this phone").performClick()
        compose.waitForIdle()

        assertEquals(0, compose.onAllNodesWithText("Report saved").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Couldn’t save", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun aReportThatCannotBeMade_offersTryAgain_andRecovers() {
        job()
        pdf.failWith = IOException("disk full")
        openReport()

        waitForText("Couldn’t make the report")
        compose.onNodeWithText("Share with client").assertIsNotEnabled()

        pdf.failWith = null
        compose.onNodeWithText("Try again").performClick()

        waitForReport()
    }
}
