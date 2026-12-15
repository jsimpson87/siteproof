package app.siteproof.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.AppContainer
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.data.photo.PhotoEncoder
import app.siteproof.data.location.LocateResult
import app.siteproof.domain.model.ClientInput
import app.siteproof.domain.model.JobInput
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf
import app.siteproof.ui.theme.SiteproofTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SiteproofAppTest {

    @get:Rule
    val compose = createComposeRule()

    /** Stands in for GPS + Geocoder; tests set what "Use current location" returns. */
    private var locateResult: LocateResult = LocateResult.NoFix

    private val container = AppContainer(
        context = ApplicationProvider.getApplicationContext<Context>(),
        clock = Clock.fixed(Instant.parse("2026-12-05T08:00:00Z"), ZoneOffset.UTC),
        databaseFactory = { Room.inMemoryDatabaseBuilder(it, SiteproofDatabase::class.java).build() },
        addressLookupOverride = { locateResult },
    )

    private fun addressField() = compose.onNode(hasSetTextAction() and hasText("Site address"))

    private fun openNewJobEditor() {
        waitForText("Jobs")
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("New job")).fetchSemanticsNodes().isNotEmpty() }
        newJobButton().performClick()
        waitForText("Job title")
    }

    @After
    fun tearDown() = container.database.close()

    private fun launch(darkTheme: Boolean = false) {
        compose.setContent { SiteproofTheme(darkTheme = darkTheme) { SiteproofApp(container) } }
    }

    /** Room delivers on its own threads, which the compose test clock does not track. */
    private fun waitForText(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Found by its spoken label, as TalkBack users find it. */
    private fun newJobButton() = compose.onNodeWithContentDescription("New job")

    @Test
    fun emptyDatabase_showsJobsTitleAndActiveEmptyState() {
        launch()
        waitForText("No active jobs")
        compose.onNodeWithText("Jobs").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "night")
    fun emptyDatabase_rendersInDarkTheme() {
        launch(darkTheme = true)
        waitForText("No active jobs")
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp")
    fun emptyDatabase_fitsSmallPhone() {
        launch()
        waitForText("No active jobs")
        newJobButton().assertIsDisplayed()
    }

    @Test
    fun createJob_opensDetail_thenAppearsInList() {
        launch()
        waitForText("No active jobs")

        newJobButton().performClick()
        waitForText("Job title")
        compose.onNode(hasSetTextAction() and hasText("Job title")).performTextInput("Boiler swap")
        compose.onNodeWithText("Save").performClick()

        // The editor is replaced by the new job's detail screen (it has an Edit action).
        waitForText("Edit")
        compose.onNodeWithText("Boiler swap").assertIsDisplayed()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Save").fetchSemanticsNodes().isEmpty() }

        // Back goes to the list (not the editor), where the job is now listed.
        compose.onNodeWithContentDescription("Back").performClick()
        waitForText("Jobs")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Edit").fetchSemanticsNodes().isEmpty() }
        compose.onAllNodesWithText("Boiler swap").onFirst().assertIsDisplayed()
        compose.onAllNodesWithText("No active jobs").assertCountEquals(0)
    }

    @Test
    fun saveWithoutTitle_showsValidationError() {
        launch()
        waitForText("No active jobs")
        newJobButton().performClick()
        waitForText("Job title")
        compose.onNodeWithText("Save").performClick()
        waitForText("Give the job a title")
    }

    @Test
    fun addressSuggestions_fromEarlierJobs_fillTheField() {
        runBlocking { container.jobRepository.create(JobInput("Boiler swap", siteAddress = "14 Elm Road, Leeds")) }
        launch()
        openNewJobEditor()

        addressField().performTextInput("elm")
        waitForText("Previous addresses")
        compose.onNodeWithText("14 Elm Road, Leeds").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodes(hasSetTextAction() and hasText("14 Elm Road, Leeds")).fetchSemanticsNodes().isNotEmpty()
        }
        // The picked address matches exactly, so the list closes.
        compose.onAllNodesWithText("Previous addresses").assertCountEquals(0)
    }

    @Test
    fun useCurrentLocation_withPermission_fillsAddressAndFlagsApproximate() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        locateResult = LocateResult.Found("1 Test Street, Leeds LS1 1AA", approximate = true)
        launch()
        openNewJobEditor()

        compose.onNodeWithContentDescription("Use current location").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodes(hasSetTextAction() and hasText("1 Test Street, Leeds LS1 1AA")).fetchSemanticsNodes().isNotEmpty()
        }
        waitForText("Approximate location only. Check the address.")
    }

    @Test
    fun useCurrentLocation_whenLocationIsOff_explainsWhatToDo() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        locateResult = LocateResult.LocationOff
        launch()
        openNewJobEditor()

        compose.onNodeWithContentDescription("Use current location").performClick()
        waitForText("Location is turned off. Turn it on in your phone's settings, or type the address.")
    }
    /** The client form's Save (the job editor's Save is still composed behind the dialog). */
    private fun formSaveButton() = compose.onNode(hasText("Save") and hasAnyAncestor(isDialog()))

    @Test
    fun newClient_fromJobEditor_isChosenAndShownOnJob() {
        launch()
        openNewJobEditor()
        compose.onNode(hasSetTextAction() and hasText("Job title")).performTextInput("Boiler swap")

        compose.onNodeWithText("Add a client (optional)").performClick()
        waitForText("Choose client")
        waitForText("No clients yet. Add one and it will be here for your next job.")
        compose.onNodeWithText("New client").performClick()
        waitForText("Phone")
        compose.onNode(hasSetTextAction() and hasText("Name")).performTextInput("Sam Patel")
        compose.onNode(hasSetTextAction() and hasText("Phone")).performTextInput("07700 900123")
        formSaveButton().performClick()

        // Back in the job editor (form closed) with the new client chosen.
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Phone").fetchSemanticsNodes().isEmpty() }
        waitForText("Sam Patel")
        compose.onNodeWithText("07700 900123").assertIsDisplayed()

        compose.onNodeWithText("Save").performClick()
        waitForText("Edit")
        compose.onAllNodesWithText("Sam Patel", substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    fun existingClient_canBeSearchedAndChosen() {
        runBlocking {
            container.clientRepository.create(ClientInput("Sam Patel"))
            container.clientRepository.create(ClientInput("Jo Brown", email = "jo@brown-builders.co.uk"))
        }
        launch()
        openNewJobEditor()

        compose.onNodeWithText("Add a client (optional)").performClick()
        waitForText("Jo Brown")
        compose.onNode(hasSetTextAction() and hasText("Search name, phone or email")).performTextInput("builders")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Sam Patel").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Jo Brown").performClick()

        compose.waitUntil(5_000) { compose.onAllNodesWithText("Choose client").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Jo Brown").assertIsDisplayed()
        compose.onNodeWithContentDescription("Remove client from job").performClick()
        waitForText("Add a client (optional)")
    }

    @Test
    fun newClient_withoutName_showsValidationError() {
        launch()
        openNewJobEditor()
        compose.onNodeWithText("Add a client (optional)").performClick()
        waitForText("New client")
        compose.onNodeWithText("New client").performClick()
        waitForText("Phone")
        formSaveButton().performClick()
        waitForText("Give the client a name")
    }
    /** A job with one real JPEG on its timeline, taken "now" (the test clock). */
    private fun jobWithPhoto(title: String): String = runBlocking {
        val jobId = container.jobRepository.create(JobInput(title))
        val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.GRAY) }
        container.photoRepository.addPhoto(jobId, null, PhotoEncoder.encode(bitmap, 0))
        jobId
    }

    private fun openJob(title: String) {
        waitForText(title)
        compose.onAllNodesWithText(title).onFirst().performClick()
        waitForText("Started")
    }

    @Test
    fun photoOnTimeline_opensInViewer_andCanBeDeleted() {
        jobWithPhoto("Boiler swap")
        launch()
        openJob("Boiler swap")

        waitForText("TODAY")
        compose.onNodeWithContentDescription("Photo 1 of 1").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Photo 1 of 1") and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithContentDescription("Delete photo").performClick()
        waitForText("Delete this photo?")
        compose.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()

        waitForText("Nothing captured yet")
        compose.onAllNodes(isDialog()).assertCountEquals(0)
    }

    @Test
    fun takePhotoButton_opensCamera_whichAsksForPermission() {
        container.let { runBlocking { it.jobRepository.create(JobInput("Boiler swap")) } }
        launch()
        openJob("Boiler swap")

        compose.onNodeWithContentDescription("Take photo").performClick()
        waitForText("Allow the camera")
        compose.onNodeWithContentDescription("Close").performClick()
        waitForText("Nothing captured yet")
    }
    @Test
    fun noteAndMeasurement_addEditAndDelete() {
        runBlocking { container.jobRepository.create(JobInput("Rewire")) }
        launch()
        openJob("Rewire")

        // Note: add.
        compose.onNodeWithContentDescription("Add note").performClick()
        waitForText("New note")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("Breaker scorched on line side")
        compose.onNode(hasText("Save") and hasAnyAncestor(isDialog())).performClick()
        waitForText("Breaker scorched on line side")
        compose.waitUntil(5_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }

        // Measurement: add with a one-tap unit.
        compose.onNodeWithContentDescription("Add measurement").performClick()
        waitForText("New measurement")
        compose.onNode(hasSetTextAction() and hasText("What was measured")).performTextInput("Service drop")
        compose.onNode(hasSetTextAction() and hasText("Value")).performTextInput("3.2")
        compose.onNode(hasText("m") and hasAnyAncestor(isDialog())).performClick()
        compose.onNode(hasText("Save") and hasAnyAncestor(isDialog())).performClick()
        waitForText("3.2 m")
        compose.onNodeWithText("Service drop").assertIsDisplayed()

        // Note: edit, then delete.
        compose.onNodeWithText("Breaker scorched on line side").performClick()
        waitForText("Edit note")
        compose.onNodeWithText("Delete from job").performClick()
        waitForText("Delete this item?")
        compose.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Breaker scorched on line side").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("3.2 m").assertIsDisplayed()
    }

    @Test
    fun emptyNote_showsError() {
        runBlocking { container.jobRepository.create(JobInput("Rewire")) }
        launch()
        openJob("Rewire")
        compose.onNodeWithContentDescription("Add note").performClick()
        waitForText("New note")
        compose.onNode(hasText("Save") and hasAnyAncestor(isDialog())).performClick()
        waitForText("Write something, or close to cancel")
    }
}
