package app.siteproof.ui

import android.content.Context
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.AppContainer
import app.siteproof.data.db.SiteproofDatabase
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobStatus
import app.siteproof.domain.model.Measurement
import app.siteproof.domain.model.MeasurementInput
import app.siteproof.domain.model.Note
import app.siteproof.domain.model.NoteInput
import app.siteproof.ui.theme.SiteproofTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** C-2: adding, editing and deleting notes and measurements from a job's timeline. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NotesAndMeasurementsTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    private val container by lazy {
        AppContainer(
            context = ApplicationProvider.getApplicationContext<Context>(),
            clock = Clock.fixed(Instant.parse("2026-12-05T09:35:00Z"), ZoneOffset.UTC),
            databaseFactory = { Room.inMemoryDatabaseBuilder(it, SiteproofDatabase::class.java).build() },
            mediaRoot = temp.newFolder("media"),
        )
    }

    @After
    fun tearDown() = container.database.close()

    private fun waitForText(text: String, substring: Boolean = false) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForNoText(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }
    }

    private fun waitForDescription(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun field(label: String): SemanticsNodeInteraction = compose.onNode(hasSetTextAction() and hasText(label))

    private fun job(title: String, status: JobStatus = JobStatus.ACTIVE, seed: suspend (String) -> Unit = {}): String = runBlocking {
        val id = container.jobRepository.create(JobInput(title))
        seed(id)
        if (status != JobStatus.ACTIVE) container.jobRepository.setStatus(id, status)
        id
    }

    private fun entries(jobId: String) = runBlocking { container.entryRepository.observeEntries(jobId).first() }

    private fun launchAndOpenJob(title: String) {
        compose.setContent { SiteproofTheme { SiteproofApp(container) } }
        waitForText(title)
        compose.onAllNodesWithText(title).onFirst().performClick()
        waitForText("Edit")
    }

    @Test
    fun dock_offersNotePhotoAndMeasure() {
        job("Panel upgrade")
        launchAndOpenJob("Panel upgrade")
        compose.onNodeWithContentDescription("Add note").assertIsDisplayed()
        compose.onNodeWithContentDescription("Take photo").assertIsDisplayed()
        compose.onNodeWithContentDescription("Add measurement").assertIsDisplayed()
        waitForText("Use Voice, Note, Photo or Measure below", substring = true)
    }

    @Test
    fun addNote_savesIt_andShowsItOnTheTimeline() {
        val jobId = job("Panel upgrade")
        launchAndOpenJob("Panel upgrade")

        compose.onNodeWithContentDescription("Add note").performClick()
        waitForText("New note")
        field("Note").performTextInput("Main breaker shows heat discoloration.")
        compose.onNodeWithText("Save").performClick()

        waitForNoText("New note")
        compose.onNodeWithText("Main breaker shows heat discoloration.").assertIsDisplayed()
        val saved = entries(jobId).single() as Note
        assertEquals("Main breaker shows heat discoloration.", saved.text)
        assertEquals(Instant.parse("2026-12-05T09:35:00Z"), saved.capturedAt)
    }

    @Test
    fun addMeasurement_savesLabelAndValue_andShowsTheCard() {
        val jobId = job("Panel upgrade")
        launchAndOpenJob("Panel upgrade")

        compose.onNodeWithContentDescription("Add measurement").performClick()
        waitForText("New measurement")
        field("What you measured").performTextInput("Service drop clearance")
        field("Value").performTextInput("3.2 m")
        compose.onNodeWithText("Save").performClick()

        waitForNoText("New measurement")
        waitForDescription("Measurement, Service drop clearance: 3.2 m")
        val saved = entries(jobId).single() as Measurement
        assertEquals("Service drop clearance", saved.label)
        assertEquals("3.2 m", saved.value)
    }

    @Test
    fun emptyInput_isRefused_withAReason() {
        val jobId = job("Panel upgrade")
        launchAndOpenJob("Panel upgrade")

        compose.onNodeWithContentDescription("Add measurement").performClick()
        waitForText("New measurement")
        field("Value").performTextInput("3.2 m")
        compose.onNodeWithText("Save").performClick()
        waitForText("Say what you measured")

        assertEquals(0, entries(jobId).size)
    }

    @Test
    fun tappingANote_opensItForEditing_andSavesTheChange() {
        val jobId = job("Panel upgrade") { container.entryRepository.add(it, NoteInput("Replace cable")) }
        launchAndOpenJob("Panel upgrade")

        compose.onNodeWithText("Replace cable").performClick()
        waitForText("Edit note")
        waitForText("Added 9:35", substring = true) // "AM" follows a narrow no-break space on newer JDKs
        field("Note").performTextClearance()
        field("Note").performTextInput("Replace service entrance cable")
        compose.onNodeWithText("Save").performClick()

        waitForNoText("Edit note")
        compose.onNodeWithText("Replace service entrance cable").assertIsDisplayed()
        assertEquals("Replace service entrance cable", (entries(jobId).single() as Note).text)
    }

    @Test
    fun deleteMeasurement_afterConfirming_removesTheCard() {
        val jobId = job("Panel upgrade") {
            container.entryRepository.add(it, MeasurementInput("Window width", "1.2 m"))
            container.entryRepository.add(it, NoteInput("Keep me"))
        }
        launchAndOpenJob("Panel upgrade")

        waitForDescription("Measurement, Window width: 1.2 m")
        compose.onNode(hasContentDescription("Measurement, Window width: 1.2 m")).performClick()
        waitForText("Edit measurement")
        compose.onNodeWithText("Delete measurement").performClick()
        waitForText("Delete this measurement?")
        compose.onNode(hasText("Delete measurement") and hasAnyAncestor(isDialog())).performClick()

        waitForText("Keep me")
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription("Measurement, Window width: 1.2 m")).fetchSemanticsNodes().isEmpty()
        }
        assertEquals(listOf("Keep me"), entries(jobId).map { (it as Note).text })
    }

    @Test
    fun closingWithUnsavedText_asksFirst_andDiscardSavesNothing() {
        val jobId = job("Panel upgrade")
        launchAndOpenJob("Panel upgrade")

        compose.onNodeWithContentDescription("Add note").performClick()
        waitForText("New note")
        field("Note").performTextInput("Half a thought")
        compose.onNodeWithContentDescription("Close").performClick()
        waitForText("Discard changes?")
        compose.onNodeWithText("Discard").performClick()

        waitForText("Use Voice, Note, Photo or Measure below", substring = true)
        waitForNoText("Half a thought")
        assertEquals(0, entries(jobId).size)
    }

    @Test
    fun archivedJob_showsItsNotes_butHasNoDock() {
        job("Old job", JobStatus.ARCHIVED) { container.entryRepository.add(it, NoteInput("Done and dusted")) }
        compose.setContent { SiteproofTheme { SiteproofApp(container) } }
        waitForText("Archived", substring = true)
        compose.onAllNodesWithText("Archived", substring = true).onFirst().performClick()
        waitForText("Old job")
        compose.onNodeWithText("Old job").performClick()

        waitForText("Done and dusted")
        assertEquals(0, compose.onAllNodes(hasContentDescription("Add note")).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodes(hasContentDescription("Add measurement")).fetchSemanticsNodes().size)
    }
}
