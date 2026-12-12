package app.siteproof.ui

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.AppContainer
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.files.TestImages
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobStatus
import app.siteproof.ui.camera.CameraStatus
import app.siteproof.ui.camera.CameraScreen
import app.siteproof.ui.camera.CameraUiState
import app.siteproof.ui.camera.FakePhotoCamera
import app.siteproof.ui.camera.FlashMode
import app.siteproof.ui.theme.SiteproofTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** C-1: taking photos from a job, seeing them on its timeline, viewing and deleting them. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoCaptureTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    private val camera = FakePhotoCamera()

    private val container by lazy {
        AppContainer(
            context = ApplicationProvider.getApplicationContext<Context>(),
            clock = Clock.fixed(Instant.parse("2026-12-05T08:00:00Z"), ZoneOffset.UTC),
            databaseFactory = { Room.inMemoryDatabaseBuilder(it, SiteproofDatabase::class.java).build() },
            mediaRoot = temp.newFolder("media"),
            cameraFactory = { camera },
        )
    }

    @After
    fun tearDown() = container.database.close()

    private fun grantCamera() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(Manifest.permission.CAMERA)
    }

    private fun waitForText(text: String, substring: Boolean = false) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForDescription(text: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForNoDescription(text: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription(text, substring = true)).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun jobWithPhotos(title: String, photos: Int, status: JobStatus = JobStatus.ACTIVE): String = runBlocking {
        val id = container.jobRepository.create(JobInput(title))
        repeat(photos) { i ->
            val shot = TestImages.jpeg(temp.root.resolve("seed/$i.jpg"))
            container.photoRepository.addPhoto(id, shot, Instant.parse("2026-12-05T08:00:00Z").plusSeconds(i * 30L))
        }
        if (status != JobStatus.ACTIVE) container.jobRepository.setStatus(id, status)
        id
    }

    private fun launchAndOpenJob(title: String) {
        compose.setContent { SiteproofTheme { SiteproofApp(container) } }
        waitForText(title)
        compose.onAllNodesWithText(title).onFirst().performClick()
        waitForText("Edit")
    }

    @Test
    fun newJob_showsPhotoButtonAndInvitesFirstPhoto() {
        jobWithPhotos("Boiler swap", photos = 0)
        launchAndOpenJob("Boiler swap")
        waitForText("Use Voice, Note, Photo or Measure below", substring = true)
        compose.onNodeWithContentDescription("Take photo").assertIsDisplayed()
    }

    @Test
    fun takePhotos_addsThemToTheJobTimeline() {
        val jobId = jobWithPhotos("Boiler swap", photos = 0)
        grantCamera()
        launchAndOpenJob("Boiler swap")

        compose.onNodeWithContentDescription("Take photo").performClick()
        waitForDescription("Close camera")
        waitForNoDescription("More job actions") // the job screen has gone

        compose.onNodeWithContentDescription("Take photo").performClick()
        waitForText("1 photo added to the job")
        compose.onNodeWithContentDescription("Take photo").performClick()
        waitForText("2 photos added to the job")

        compose.onNodeWithText("Done").performClick()
        waitForText("TODAY")
        waitForDescription("Photo 1 of 2")
        waitForDescription("Photo 2 of 2")
        assertEquals(2, runBlocking { container.photoRepository.observePhotos(jobId).first().size })
        assertEquals(emptyList<String>(), container.captureDir.list()?.toList().orEmpty())
    }

    @Test
    fun cameraFailure_explainsAndAddsNothing() {
        val jobId = jobWithPhotos("Boiler swap", photos = 0)
        grantCamera()
        camera.failCapture = true
        launchAndOpenJob("Boiler swap")

        compose.onNodeWithContentDescription("Take photo").performClick()
        waitForDescription("Close camera")
        waitForNoDescription("More job actions")
        compose.onNodeWithContentDescription("Take photo").performClick()

        waitForText("That photo couldn't be saved", substring = true)
        assertEquals(0, runBlocking { container.photoRepository.observePhotos(jobId).first().size })
    }

    @Test
    fun cameraUnavailable_saysSo_andShutterIsOff() {
        jobWithPhotos("Boiler swap", photos = 0)
        grantCamera()
        camera.status = CameraStatus.UNAVAILABLE
        launchAndOpenJob("Boiler swap")

        compose.onNodeWithContentDescription("Take photo").performClick()
        waitForText("The camera can't open", substring = true)
        waitForNoDescription("More job actions")
        compose.onNodeWithContentDescription("Take photo").assertIsNotEnabled()
    }

    @Test
    fun cameraWithoutPermission_offersSettings() {
        compose.setContent {
            SiteproofTheme {
                CameraScreen(
                    state = CameraUiState(),
                    permitted = false,
                    flash = FlashMode.OFF,
                    onFlashChange = {},
                    onCapture = {},
                    onClose = {},
                    onOpenSettings = {},
                    viewfinder = {},
                )
            }
        }
        waitForText("Camera access is off")
        compose.onNodeWithText("Open settings").assertIsDisplayed()
        compose.onNodeWithContentDescription("Take photo").assertIsNotEnabled()
    }

    @Test
    fun flashButton_cyclesOffAutoOn() {
        jobWithPhotos("Boiler swap", photos = 0)
        grantCamera()
        launchAndOpenJob("Boiler swap")
        compose.onNodeWithContentDescription("Take photo").performClick()
        waitForText("Flash off")
        compose.onNodeWithText("Flash off").performClick()
        waitForText("Flash auto")
        compose.onNodeWithText("Flash auto").performClick()
        waitForText("Flash on")
        compose.waitUntil(5_000) { camera.lastFlash == FlashMode.ON }
    }

    @Test
    fun photo_opensInViewer_andCanBeDeleted() {
        val jobId = jobWithPhotos("Boiler swap", photos = 2)
        launchAndOpenJob("Boiler swap")

        waitForDescription("Photo 2 of 2")
        compose.onNode(hasContentDescription("Photo 2 of 2", substring = true)).performClick()
        waitForText("2 of 2")

        compose.onNodeWithContentDescription("Delete photo").performClick()
        waitForText("Delete this photo?")
        compose.onNode(hasText("Delete photo") and hasAnyAncestor(isDialog())).performClick()

        waitForText("1 of 1")
        assertEquals(1, runBlocking { container.photoRepository.observePhotos(jobId).first().size })
        assertEquals(1, temp.root.resolve("media/photos/$jobId").list()!!.size)

        // Deleting the last photo closes the viewer.
        compose.onNodeWithContentDescription("Delete photo").performClick()
        compose.onNode(hasText("Delete photo") and hasAnyAncestor(isDialog())).performClick()
        waitForText("Use Voice, Note, Photo or Measure below", substring = true)
    }

    @Test
    fun manyPhotosTakenTogether_showAsOneCardWithACount() {
        jobWithPhotos("Boiler swap", photos = 5)
        launchAndOpenJob("Boiler swap")
        waitForText("+2")
        waitForDescription("Photo 1 of 5")
    }

    @Test
    fun archivedJob_hasNoPhotoButton() {
        jobWithPhotos("Old job", photos = 0, status = JobStatus.ARCHIVED)
        compose.setContent { SiteproofTheme { SiteproofApp(container) } }
        waitForText("Archived", substring = true)
        compose.onAllNodesWithText("Archived", substring = true).onFirst().performClick()
        waitForText("Old job")
        compose.onNodeWithText("Old job").performClick()
        waitForText("Move the job back to active to add photos", substring = true)
        compose.onAllNodes(hasContentDescription("Take photo")).fetchSemanticsNodes().let { assertEquals(0, it.size) }
    }
}
