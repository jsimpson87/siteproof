package app.siteproof.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.AppContainer
import app.siteproof.data.db.SiteproofDatabase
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

    private val container = AppContainer(
        context = ApplicationProvider.getApplicationContext<Context>(),
        clock = Clock.fixed(Instant.parse("2026-12-05T08:00:00Z"), ZoneOffset.UTC),
        databaseFactory = { Room.inMemoryDatabaseBuilder(it, SiteproofDatabase::class.java).build() },
    )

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
}
